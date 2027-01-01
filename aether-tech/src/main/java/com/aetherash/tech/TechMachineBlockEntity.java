package com.aetherash.tech;

import com.aetherash.core.AetherCoreMod;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.screen.NamedScreenHandlerFactory;
import net.minecraft.screen.PropertyDelegate;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.text.Text;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class TechMachineBlockEntity extends BlockEntity implements Inventory, NamedScreenHandlerFactory, IAetherEnergy {
    public enum MachineType {
        DYNAMO("苍穹发电机", 10000, false),
        CRUSHER("魔导粉碎机", 8000, true),
        ALLOY_SMELTER("魔导合金熔炉", 8000, true);

        public final String title;
        public final int maxEnergy;
        public final boolean receiver;

        MachineType(String title, int maxEnergy, boolean receiver) {
            this.title = title;
            this.maxEnergy = maxEnergy;
            this.receiver = receiver;
        }
    }

    private final MachineType machineType;
    private final DefaultedList<ItemStack> items = DefaultedList.ofSize(3, ItemStack.EMPTY);
    private int energy = 0;
    private int progress = 0;
    private int maxProgress = 100;
    private int burnTime = 0;
    // v5.0 Optimization: cache connected conduit receiver positions & refresh only every 40 ticks (8x less BFS & GC!)
    private final List<BlockPos> cachedReceivers = new ArrayList<>();
    private long lastTopologyScan = -100L;

    protected final PropertyDelegate properties = new PropertyDelegate() {
        @Override public int get(int index) {
            return switch (index) {
                case 0 -> energy;
                case 1 -> machineType.maxEnergy;
                case 2 -> progress;
                case 3 -> maxProgress;
                default -> 0;
            };
        }
        @Override public void set(int index, int value) {
            switch (index) {
                case 0 -> energy = value;
                case 2 -> progress = value;
                case 3 -> maxProgress = value;
            }
        }
        @Override public int size() { return 4; }
    };

    public TechMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, MachineType machineType) {
        super(type, pos, state);
        this.machineType = machineType;
    }

    public static TechMachineBlockEntity createDynamo(BlockPos pos, BlockState state) {
        return new TechMachineBlockEntity(AetherTechMod.DYNAMO_BE, pos, state, MachineType.DYNAMO);
    }
    public static TechMachineBlockEntity createCrusher(BlockPos pos, BlockState state) {
        return new TechMachineBlockEntity(AetherTechMod.CRUSHER_BE, pos, state, MachineType.CRUSHER);
    }
    public static TechMachineBlockEntity createSmelter(BlockPos pos, BlockState state) {
        return new TechMachineBlockEntity(AetherTechMod.SMELTER_BE, pos, state, MachineType.ALLOY_SMELTER);
    }

    @Override public int getEnergy() { return energy; }
    @Override public int getMaxEnergy() { return machineType.maxEnergy; }
    @Override public boolean canReceive() { return machineType.receiver; }

    @Override
    public int receiveEnergy(int maxReceive) {
        if (!canReceive()) return 0;
        int accepted = Math.min(machineType.maxEnergy - energy, maxReceive);
        if (accepted > 0) {
            energy += accepted;
        }
        return accepted;
    }

    private static int getFuelValue(Item item) {
        if (item == Items.COAL || item == Items.CHARCOAL) return 160;
        if (item == Items.BLAZE_ROD) return 400;
        if (item == AetherCoreMod.AETHER_DUST) return 520;
        if (item == AetherCoreMod.CRIMSON_SHARD) return 800;
        return 0;
    }

    private static ItemStack getCrusherOutput(ItemStack in) {
        if (in.isOf(Items.RAW_IRON) || in.isOf(Items.IRON_ORE)) return new ItemStack(AetherTechMod.CRUSHED_IRON, 2);
        if (in.isOf(Items.RAW_GOLD) || in.isOf(Items.GOLD_ORE)) return new ItemStack(AetherTechMod.CRUSHED_GOLD, 2);
        if (in.isOf(Items.RAW_COPPER) || in.isOf(Items.COPPER_ORE)) return new ItemStack(AetherTechMod.CRUSHED_COPPER, 2);
        if (in.isOf(AetherCoreMod.RAW_AETHERIUM)) return new ItemStack(AetherTechMod.CRUSHED_AETHERIUM, 2);
        if (in.isOf(AetherCoreMod.AETHERIUM_INGOT)) return new ItemStack(AetherCoreMod.AETHER_DUST, 2);
        return ItemStack.EMPTY;
    }

    private static ItemStack getSmelterOutput(ItemStack a, ItemStack b) {
        if ((a.isOf(Items.IRON_INGOT) && b.isOf(Items.COAL)) || (b.isOf(Items.IRON_INGOT) && a.isOf(Items.COAL))) {
            return new ItemStack(AetherCoreMod.CINDERSTEEL_INGOT, 2);
        }
        if ((a.isOf(Items.COPPER_INGOT) && b.isOf(Items.GOLD_INGOT)) || (b.isOf(Items.COPPER_INGOT) && a.isOf(Items.GOLD_INGOT))) {
            return new ItemStack(AetherCoreMod.RUNIC_BRASS_INGOT, 2);
        }
        if ((a.isOf(AetherCoreMod.AETHER_DUST) && b.isOf(AetherCoreMod.CINDERSTEEL_INGOT))
                || (b.isOf(AetherCoreMod.AETHER_DUST) && a.isOf(AetherCoreMod.CINDERSTEEL_INGOT))) {
            return new ItemStack(AetherCoreMod.AETHERIUM_INGOT, 1);
        }
        return ItemStack.EMPTY;
    }

    private boolean canInsertOutput(ItemStack result) {
        if (result.isEmpty()) return false;
        ItemStack out = items.get(2);
        if (out.isEmpty()) return true;
        return ItemStack.canCombine(out, result) && out.getCount() + result.getCount() <= out.getMaxCount();
    }

    private void insertOutput(ItemStack result) {
        ItemStack out = items.get(2);
        if (out.isEmpty()) {
            items.set(2, result.copy());
        } else {
            out.increment(result.getCount());
        }
    }

    public static void tick(World world, BlockPos pos, BlockState state, TechMachineBlockEntity be) {
        if (world.isClient) return;
        switch (be.machineType) {
            case DYNAMO -> tickDynamo(world, pos, be);
            case CRUSHER -> tickCrusher(world, be);
            case ALLOY_SMELTER -> tickSmelter(world, be);
        }
    }

    private static void refreshTopology(World world, BlockPos origin, TechMachineBlockEntity be) {
        be.cachedReceivers.clear();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        visited.add(origin);
        queue.add(origin);
        int budget = 40;
        while (!queue.isEmpty() && budget-- > 0) {
            BlockPos cur = queue.poll();
            for (Direction d : Direction.values()) {
                BlockPos nxt = cur.offset(d);
                if (!visited.add(nxt) || !world.isChunkLoaded(nxt)) continue;
                BlockEntity nbe = world.getBlockEntity(nxt);
                if (nbe instanceof IAetherEnergy recv && recv.canReceive()) {
                    be.cachedReceivers.add(nxt.toImmutable());
                } else if (world.getBlockState(nxt).isOf(AetherTechMod.AETHER_CONDUIT)) {
                    queue.add(nxt);
                }
            }
        }
        be.lastTopologyScan = world.getTime();
    }

    private static void tickDynamo(World world, BlockPos pos, TechMachineBlockEntity be) {
        long t = world.getTime();
        if (be.burnTime > 0) {
            be.burnTime--;
            be.energy = Math.min(be.machineType.maxEnergy, be.energy + 45);
            be.progress = be.burnTime;
            if (t % 20 == 0 || be.burnTime == 0) be.markDirty();
        } else if (be.energy < be.machineType.maxEnergy) {
            ItemStack fuel = be.items.get(0);
            int val = getFuelValue(fuel.getItem());
            if (val > 0) {
                fuel.decrement(1);
                be.burnTime = val;
                be.maxProgress = val;
                be.progress = val;
                be.markDirty();
            }
        }
        // Staggered cached energy delivery (BFS only every 40 ticks, chunk-safe!)
        if (be.energy > 0 && ((t + pos.asLong()) % 5 == 0)) {
            if (t - be.lastTopologyScan >= 40) {
                refreshTopology(world, pos, be);
            }
            boolean changed = false;
            for (BlockPos targetPos : be.cachedReceivers) {
                if (be.energy <= 0) break;
                if (!world.isChunkLoaded(targetPos)) continue;
                BlockEntity nbe = world.getBlockEntity(targetPos);
                if (nbe instanceof IAetherEnergy recv && recv.canReceive()) {
                    int sent = recv.receiveEnergy(Math.min(200, be.energy));
                    if (sent > 0) {
                        be.energy -= sent;
                        changed = true;
                    }
                }
            }
            if (changed && t % 20 == 0) be.markDirty();
        }
    }

    private static void tickCrusher(World world, TechMachineBlockEntity be) {
        ItemStack in = be.items.get(0);
        if (in.isEmpty() && be.progress == 0) return;
        ItemStack res = getCrusherOutput(in);
        be.maxProgress = 80;
        if (!res.isEmpty() && be.canInsertOutput(res) && be.energy >= 25) {
            be.energy -= 25;
            be.progress++;
            if (be.progress >= be.maxProgress) {
                in.decrement(1);
                be.insertOutput(res);
                be.progress = 0;
                be.markDirty();
            } else if (world.getTime() % 20 == 0) {
                be.markDirty();
            }
        } else if (be.progress > 0) {
            be.progress = Math.max(0, be.progress - 2);
            if (be.progress == 0) be.markDirty();
        }
    }

    private static void tickSmelter(World world, TechMachineBlockEntity be) {
        ItemStack a = be.items.get(0);
        ItemStack b = be.items.get(1);
        if ((a.isEmpty() || b.isEmpty()) && be.progress == 0) return;
        ItemStack res = getSmelterOutput(a, b);
        be.maxProgress = 100;
        if (!res.isEmpty() && be.canInsertOutput(res) && be.energy >= 35) {
            be.energy -= 35;
            be.progress++;
            if (be.progress >= be.maxProgress) {
                a.decrement(1);
                b.decrement(1);
                be.insertOutput(res);
                be.progress = 0;
                be.markDirty();
            } else if (world.getTime() % 20 == 0) {
                be.markDirty();
            }
        } else if (be.progress > 0) {
            be.progress = Math.max(0, be.progress - 2);
            if (be.progress == 0) be.markDirty();
        }
    }

    @Override public Text getDisplayName() { return Text.literal(machineType.title); }
    @Nullable @Override public ScreenHandler createMenu(int syncId, PlayerInventory inv, PlayerEntity player) {
        return new TechMachineScreenHandler(syncId, inv, this, properties);
    }

    @Override public int size() { return items.size(); }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getStack(int slot) { return items.get(slot); }
    @Override public ItemStack removeStack(int slot, int amount) { ItemStack s = Inventories.splitStack(items, slot, amount); if (!s.isEmpty()) markDirty(); return s; }
    @Override public ItemStack removeStack(int slot) { return Inventories.removeStack(items, slot); }
    @Override public void setStack(int slot, ItemStack stack) { items.set(slot, stack); markDirty(); }
    @Override public boolean canPlayerUse(PlayerEntity player) { return true; }
    @Override public void clear() { items.clear(); }

    @Override
    protected void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        nbt.putInt("SchemaVersion", 1);
        Inventories.writeNbt(nbt, items);
        nbt.putInt("Energy", energy);
        nbt.putInt("Progress", progress);
        nbt.putInt("MaxProgress", maxProgress);
        nbt.putInt("BurnTime", burnTime);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        Inventories.readNbt(nbt, items);
        energy = nbt.getInt("Energy");
        progress = nbt.getInt("Progress");
        maxProgress = Math.max(1, nbt.getInt("MaxProgress"));
        burnTime = nbt.getInt("BurnTime");
    }
}
