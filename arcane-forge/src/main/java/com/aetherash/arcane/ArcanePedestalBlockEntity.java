package com.aetherash.arcane;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public class ArcanePedestalBlockEntity extends BlockEntity {
    private ItemStack heldItem = ItemStack.EMPTY;

    public ArcanePedestalBlockEntity(BlockPos pos, BlockState state) {
        super(ArcaneForgeMod.PEDESTAL_BE, pos, state);
    }

    public ItemStack getHeldItem() { return heldItem; }

    public void setHeldItem(ItemStack stack) {
        this.heldItem = stack;
        markDirty();
        if (world != null && !world.isClient) {
            world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
        }
    }

    @Override
    protected void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        nbt.putInt("SchemaVersion", 1);
        if (!heldItem.isEmpty()) {
            nbt.put("HeldItem", heldItem.writeNbt(new NbtCompound()));
        }
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        heldItem = nbt.contains("HeldItem") ? ItemStack.fromNbt(nbt.getCompound("HeldItem")) : ItemStack.EMPTY;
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

    public static void tick(World world, BlockPos pos, BlockState state, ArcanePedestalBlockEntity be) {
        if (!world.isClient && !be.heldItem.isEmpty() && world.getTime() % 15 == 0 && world instanceof ServerWorld sw) {
            sw.spawnParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.15, pos.getZ() + 0.5, 2, 0.12, 0.12, 0.12, 0.02);
        }
    }
}
