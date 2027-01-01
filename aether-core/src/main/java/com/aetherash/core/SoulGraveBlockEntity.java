package com.aetherash.core;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventories;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;

import java.util.UUID;

public class SoulGraveBlockEntity extends BlockEntity {
    private final DefaultedList<ItemStack> items = DefaultedList.ofSize(45, ItemStack.EMPTY);
    private String ownerName = "冒险者";
    private UUID ownerUuid;

    public SoulGraveBlockEntity(BlockPos pos, BlockState state) {
        super(AetherCoreMod.SOUL_GRAVE_BE, pos, state);
    }

    public DefaultedList<ItemStack> getItems() {
        return items;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public void setOwner(UUID uuid, String name) {
        this.ownerUuid = uuid;
        this.ownerName = name != null ? name : "冒险者";
        markDirty();
    }

    public void storeStacks(java.util.List<ItemStack> stacks) {
        for (int i = 0; i < items.size(); i++) items.set(i, ItemStack.EMPTY);
        int idx = 0;
        for (ItemStack s : stacks) {
            if (!s.isEmpty() && idx < items.size()) {
                items.set(idx++, s.copy());
            }
        }
        markDirty();
    }

    public void clearItems() {
        for (int i = 0; i < items.size(); i++) items.set(i, ItemStack.EMPTY);
        markDirty();
    }

    @Override
    protected void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        nbt.putInt("SchemaVersion", 1);
        Inventories.writeNbt(nbt, items);
        nbt.putString("OwnerName", ownerName);
        if (ownerUuid != null) nbt.putUuid("OwnerUuid", ownerUuid);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        for (int i = 0; i < items.size(); i++) items.set(i, ItemStack.EMPTY);
        Inventories.readNbt(nbt, items);
        if (nbt.contains("OwnerName")) ownerName = nbt.getString("OwnerName");
        if (nbt.containsUuid("OwnerUuid")) ownerUuid = nbt.getUuid("OwnerUuid");
    }
}
