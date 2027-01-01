package com.aetherash.arcane;

import com.aetherash.core.AetherCoreMod;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class RunicAltarBlockEntity extends BlockEntity {
    private static final BlockPos[] OFFSETS = {
            new BlockPos(2, 0, 0), new BlockPos(-2, 0, 0),
            new BlockPos(0, 0, 2), new BlockPos(0, 0, -2)
    };

    private ItemStack centerItem = ItemStack.EMPTY;
    private ItemStack pendingResult = ItemStack.EMPTY;
    private int ritualTicks = 0;

    public RunicAltarBlockEntity(BlockPos pos, BlockState state) {
        super(ArcaneForgeMod.ALTAR_BE, pos, state);
    }

    public ItemStack getCenterItem() { return centerItem; }

    public void setCenterItem(ItemStack stack) {
        this.centerItem = stack;
        markDirty();
        syncToClient();
    }

    private void syncToClient() {
        if (world != null && !world.isClient) {
            world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
        }
    }

    public boolean isCrafting() { return ritualTicks > 0; }

    public record RitualRecipe(Item center, List<Item> pedestals, Item output) {}

    public static List<RitualRecipe> getRecipes() {
        return List.of(
                // Early-Game Rituals (usable right after finding a Sunken Arcane Sanctum!)
                new RitualRecipe(Items.IRON_SWORD,
                        List.of(AetherCoreMod.ARCANE_AMBER, AetherCoreMod.ARCANE_AMBER, AetherCoreMod.TEMPERED_COPPER_INGOT, AetherCoreMod.TEMPERED_COPPER_INGOT),
                        AetherCoreMod.AMBER_SPELLBLADE),
                new RitualRecipe(Items.AMETHYST_SHARD,
                        List.of(AetherCoreMod.ARCANE_AMBER, AetherCoreMod.ARCANE_AMBER, AetherCoreMod.AETHER_SHARD, AetherCoreMod.AETHER_SHARD),
                        AetherCoreMod.VOIDGLASS_SHARD),
                new RitualRecipe(ArcaneForgeMod.ARCANE_WAND,
                        List.of(AetherCoreMod.TEMPERED_COPPER_INGOT, AetherCoreMod.TEMPERED_COPPER_INGOT, AetherCoreMod.AETHER_SHARD, AetherCoreMod.AETHER_SHARD),
                        ArcaneForgeMod.STORM_CALLER_STAFF),
                // Mid & Endgame Rituals
                new RitualRecipe(ArcaneForgeMod.RUNIC_CATALYST,
                        List.of(AetherCoreMod.AETHER_DUST, AetherCoreMod.AETHER_DUST, AetherCoreMod.VOIDGLASS_SHARD, AetherCoreMod.VOIDGLASS_SHARD),
                        ArcaneForgeMod.AETHER_FOCUS),
                new RitualRecipe(Items.ENDER_PEARL,
                        List.of(AetherCoreMod.AETHER_DUST, AetherCoreMod.AETHER_DUST, AetherCoreMod.RUNIC_BRASS_INGOT, AetherCoreMod.RUNIC_BRASS_INGOT),
                        ArcaneForgeMod.CHRONOS_BLINK_RELIC),
                new RitualRecipe(ArcaneForgeMod.ARCANE_WAND,
                        List.of(AetherCoreMod.VOIDGLASS_SHARD, AetherCoreMod.VOIDGLASS_SHARD, AetherCoreMod.CINDERSTEEL_INGOT, AetherCoreMod.CINDERSTEEL_INGOT),
                        ArcaneForgeMod.GRAVITY_STAFF),
                new RitualRecipe(ArcaneForgeMod.RUNIC_CATALYST,
                        List.of(AetherCoreMod.CRIMSON_SHARD, AetherCoreMod.CRIMSON_SHARD, AetherCoreMod.CINDERSTEEL_INGOT, AetherCoreMod.CINDERSTEEL_INGOT),
                        ArcaneForgeMod.AEGIS_WARD_TOTEM),
                new RitualRecipe(Items.BOOK,
                        List.of(Items.BLAZE_ROD, Items.BLAZE_ROD, AetherCoreMod.CRIMSON_SHARD, AetherCoreMod.CRIMSON_SHARD),
                        ArcaneForgeMod.EMBER_LANCE_GRIMOIRE)
        );
    }

    public boolean tryStartRitual(World world) {
        if (world.isClient || isCrafting() || centerItem.isEmpty()) return false;
        List<ArcanePedestalBlockEntity> peds = new ArrayList<>();
        List<Item> pedItems = new ArrayList<>();
        for (BlockPos off : OFFSETS) {
            BlockEntity be = world.getBlockEntity(pos.add(off));
            if (be instanceof ArcanePedestalBlockEntity ped && !ped.getHeldItem().isEmpty()) {
                peds.add(ped);
                pedItems.add(ped.getHeldItem().getItem());
            } else {
                return false;
            }
        }
        for (RitualRecipe r : getRecipes()) {
            if (centerItem.isOf(r.center()) && matchesUnordered(pedItems, r.pedestals())) {
                this.pendingResult = new ItemStack(r.output());
                this.ritualTicks = 100;
                world.playSound(null, pos, SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.BLOCKS, 1.0f, 1.2f);
                markDirty();
                syncToClient();
                return true;
            }
        }
        return false;
    }

    private static boolean matchesUnordered(List<Item> actual, List<Item> expected) {
        if (actual.size() != expected.size()) return false;
        List<Item> pool = new ArrayList<>(actual);
        for (Item req : expected) {
            if (!pool.remove(req)) return false;
        }
        return pool.isEmpty();
    }

    public static void tick(World world, BlockPos pos, BlockState state, RunicAltarBlockEntity be) {
        if (world.isClient) return;
        ServerWorld sw = (ServerWorld) world;
        if (!be.centerItem.isEmpty() && be.ritualTicks == 0 && world.getTime() % 20 == 0) {
            sw.spawnParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.15, pos.getZ() + 0.5, 1, 0.1, 0.1, 0.1, 0.01);
        }
        if (be.ritualTicks > 0) {
            be.ritualTicks--;
            double progress = 1.0 - (be.ritualTicks / 100.0);
            if (be.ritualTicks % 4 == 0) {
                for (BlockPos off : OFFSETS) {
                    double sx = pos.getX() + 0.5 + off.getX() * (1.0 - progress);
                    double sy = pos.getY() + 1.2 + Math.sin(progress * Math.PI) * 1.4;
                    double sz = pos.getZ() + 0.5 + off.getZ() * (1.0 - progress);
                    sw.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, sx, sy, sz, 2, 0.05, 0.05, 0.05, 0.01);
                }
            }
            if (be.ritualTicks == 0 && !be.pendingResult.isEmpty()) {
                for (BlockPos off : OFFSETS) {
                    if (world.getBlockEntity(pos.add(off)) instanceof ArcanePedestalBlockEntity ped) {
                        ped.setHeldItem(ItemStack.EMPTY);
                    }
                }
                be.centerItem = be.pendingResult.copy();
                be.pendingResult = ItemStack.EMPTY;
                LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(sw);
                if (bolt != null) {
                    bolt.refreshPositionAfterTeleport(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
                    bolt.setCosmetic(true);
                    sw.spawnEntity(bolt);
                }
                sw.spawnParticles(ParticleTypes.GLOW, pos.getX() + 0.5, pos.getY() + 1.3, pos.getZ() + 0.5, 25, 0.5, 0.5, 0.5, 0.05);
                world.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.BLOCKS, 0.9f, 1.1f);
                be.markDirty();
                be.syncToClient();
            }
        }
    }

    @Override
    protected void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        nbt.putInt("SchemaVersion", 1);
        if (!centerItem.isEmpty()) nbt.put("CenterItem", centerItem.writeNbt(new NbtCompound()));
        if (!pendingResult.isEmpty()) nbt.put("PendingResult", pendingResult.writeNbt(new NbtCompound()));
        nbt.putInt("RitualTicks", ritualTicks);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        centerItem = nbt.contains("CenterItem") ? ItemStack.fromNbt(nbt.getCompound("CenterItem")) : ItemStack.EMPTY;
        pendingResult = nbt.contains("PendingResult") ? ItemStack.fromNbt(nbt.getCompound("PendingResult")) : ItemStack.EMPTY;
        ritualTicks = nbt.getInt("RitualTicks");
    }

    @Nullable
    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt() {
        return createNbt();
    }
}
