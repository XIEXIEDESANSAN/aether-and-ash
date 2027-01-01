package com.aetherash.tech;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.PersistentState;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class MailboxState extends PersistentState {
    public static final int SCHEMA_VERSION = 1;
    public static final String STATE_KEY = "aether_frontier_mailbox";

    public static class MailEntry {
        public String senderName;
        public String recipientName; // "" means public frontier dropbox
        public ItemStack stack;

        public MailEntry(String senderName, String recipientName, ItemStack stack) {
            this.senderName = senderName;
            this.recipientName = recipientName;
            this.stack = stack;
        }
    }

    private final List<MailEntry> entries = new ArrayList<>();

    public static MailboxState get(ServerWorld world) {
        return world.getServer().getOverworld().getPersistentStateManager()
                .getOrCreate(MailboxState::fromNbt, MailboxState::new, STATE_KEY);
    }

    public void addMail(String senderName, String recipientName, ItemStack stack) {
        entries.add(new MailEntry(senderName, recipientName == null ? "" : recipientName, stack.copy()));
        markDirty();
    }

    public List<MailEntry> claimFor(String playerName) {
        List<MailEntry> claimed = new ArrayList<>();
        Iterator<MailEntry> it = entries.iterator();
        while (it.hasNext()) {
            MailEntry e = it.next();
            boolean direct = !e.recipientName.isEmpty() && e.recipientName.equalsIgnoreCase(playerName);
            boolean publicBox = e.recipientName.isEmpty() && !e.senderName.equalsIgnoreCase(playerName);
            if (direct || publicBox) {
                claimed.add(e);
                it.remove();
            }
        }
        if (!claimed.isEmpty()) markDirty();
        return claimed;
    }

    public int countFor(String playerName) {
        int c = 0;
        for (MailEntry e : entries) {
            if ((!e.recipientName.isEmpty() && e.recipientName.equalsIgnoreCase(playerName))
                    || (e.recipientName.isEmpty() && !e.senderName.equalsIgnoreCase(playerName))) {
                c++;
            }
        }
        return c;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        nbt.putInt("SchemaVersion", SCHEMA_VERSION);
        NbtList list = new NbtList();
        for (MailEntry e : entries) {
            NbtCompound tag = new NbtCompound();
            tag.putString("Sender", e.senderName);
            tag.putString("Recipient", e.recipientName);
            tag.put("Item", e.stack.writeNbt(new NbtCompound()));
            list.add(tag);
        }
        nbt.put("Mail", list);
        return nbt;
    }

    public static MailboxState fromNbt(NbtCompound nbt) {
        MailboxState st = new MailboxState();
        if (nbt.contains("Mail", NbtElement.LIST_TYPE)) {
            NbtList list = nbt.getList("Mail", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < list.size(); i++) {
                NbtCompound tag = list.getCompound(i);
                String sender = tag.contains("Sender", NbtElement.STRING_TYPE) ? tag.getString("Sender") : "未知旅人";
                String rec = tag.contains("Recipient", NbtElement.STRING_TYPE) ? tag.getString("Recipient") : "";
                if (tag.contains("Item", NbtElement.COMPOUND_TYPE)) {
                    ItemStack stack = ItemStack.fromNbt(tag.getCompound("Item"));
                    if (!stack.isEmpty()) {
                        st.entries.add(new MailEntry(sender, rec, stack));
                    }
                }
            }
        }
        return st;
    }
}
