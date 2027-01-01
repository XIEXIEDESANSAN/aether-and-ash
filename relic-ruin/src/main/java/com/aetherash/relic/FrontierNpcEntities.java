package com.aetherash.relic;

import com.aetherash.arcane.ArcaneForgeMod;
import com.aetherash.core.AetherCoreMod;
import com.aetherash.tech.AetherTechMod;
import com.aetherash.wilds.WildsPerilMod;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.SimpleMerchant;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import net.minecraft.world.World;

public class FrontierNpcEntities {

    public abstract static class BaseFrontierNpc extends PathAwareEntity {
        private static final int SCHEMA_VERSION = 1;
        private static final int[] LEVEL_XP_THRESHOLDS = {0, 10, 25, 45}; // Lv1 -> Lv2(10) -> Lv3(25) -> Lv4(45)
        private static final String[] LEVEL_NAMES = {"新手", "学徒", "老兵", "大师"};

        private BlockPos homePos = null;
        private int npcLevel = 1;
        private int npcXp = 0;

        protected BaseFrontierNpc(EntityType<? extends PathAwareEntity> type, World world) {
            super(type, world);
            this.setPersistent();
            this.setCustomName(getNpcTitle());
            this.setCustomNameVisible(false);
            equipVisualGear();
        }

        public void setHomePos(BlockPos pos) {
            this.homePos = pos.toImmutable();
        }

        public int getNpcLevel() {
            return npcLevel;
        }

        public int getNpcXp() {
            return npcXp;
        }

        protected void equipVisualGear() {}

        protected void setNonDroppingGear(EquipmentSlot slot, ItemStack stack) {
            this.equipStack(slot, stack);
            this.setEquipmentDropChance(slot, 0.0f);
        }

        public static DefaultAttributeContainer.Builder createNpcAttributes() {
            return PathAwareEntity.createMobAttributes()
                    .add(EntityAttributes.GENERIC_MAX_HEALTH, 50.0)
                    .add(EntityAttributes.GENERIC_ARMOR, 6.0)
                    .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.28)
                    .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 8.0)
                    .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 20.0);
        }

        @Override public boolean cannotDespawn() { return true; }

        protected abstract Text getNpcTitle();
        protected abstract String[] getGreetings();
        protected abstract void addOffersForTier(TradeOfferList list, int tier);

        protected TradeOfferList buildOffersForCurrentLevel() {
            TradeOfferList list = new TradeOfferList();
            for (int tier = 1; tier <= this.npcLevel; tier++) {
                addOffersForTier(list, tier);
            }
            return list;
        }

        void onTradeCompleted(PlayerEntity player, TradeOffer offer) {
            int gained = Math.max(1, offer.getMerchantExperience());
            this.npcXp += gained;
            int newLevel = this.npcLevel;
            while (newLevel < 4 && this.npcXp >= LEVEL_XP_THRESHOLDS[newLevel]) {
                newLevel++;
            }
            if (newLevel > this.npcLevel) {
                this.npcLevel = newLevel;
                if (this.getWorld() instanceof ServerWorld sw) {
                    sw.spawnParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 1.4, this.getZ(), 18, 0.5, 0.6, 0.5, 0.05);
                    this.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.9f, 1.15f);
                }
                player.sendMessage(Text.literal("§a[交易晋升] ")
                        .append(getNpcTitle())
                        .append(Text.literal(" §f已晋升为 §e" + LEVEL_NAMES[this.npcLevel - 1] + " (Lv." + this.npcLevel + ")§f！重新对话可查看新解锁的商品。")), false);
            }
        }

        @Override
        protected void initGoals() {
            this.goalSelector.add(0, new SwimGoal(this));
            this.goalSelector.add(3, new WanderAroundFarGoal(this, 0.6));
            this.goalSelector.add(4, new LookAtEntityGoal(this, PlayerEntity.class, 10.0F));
            this.goalSelector.add(5, new LookAroundGoal(this));
        }

        @Override
        public void tick() {
            super.tick();
            if (!this.getWorld().isClient) {
                if (this.homePos == null) {
                    this.homePos = this.getBlockPos().toImmutable();
                }
                if (this.age % 80 == 0 && this.getHealth() < this.getMaxHealth() && this.getTarget() == null) {
                    this.heal(1.5f);
                }
                if (this.age % 60 == 0 && this.getTarget() == null && this.homePos.getSquaredDistance(this.getBlockPos()) > 324.0) {
                    this.getNavigation().startMovingTo(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5, 0.9);
                }
            }
        }

        @Override
        public void writeCustomDataToNbt(NbtCompound nbt) {
            super.writeCustomDataToNbt(nbt);
            nbt.putInt("SchemaVersion", SCHEMA_VERSION);
            nbt.putInt("NpcLevel", npcLevel);
            nbt.putInt("NpcXp", npcXp);
            if (homePos != null) {
                nbt.putInt("HomeX", homePos.getX());
                nbt.putInt("HomeY", homePos.getY());
                nbt.putInt("HomeZ", homePos.getZ());
            }
        }

        @Override
        public void readCustomDataFromNbt(NbtCompound nbt) {
            super.readCustomDataFromNbt(nbt);
            if (nbt.contains("NpcLevel")) npcLevel = Math.max(1, Math.min(4, nbt.getInt("NpcLevel")));
            if (nbt.contains("NpcXp")) npcXp = Math.max(0, nbt.getInt("NpcXp"));
            if (nbt.contains("HomeX")) {
                homePos = new BlockPos(nbt.getInt("HomeX"), nbt.getInt("HomeY"), nbt.getInt("HomeZ"));
            }
        }

        @Override
        protected ActionResult interactMob(PlayerEntity player, Hand hand) {
            if (hand == Hand.MAIN_HAND && !this.getWorld().isClient) {
                String[] lines = getGreetings();
                player.sendMessage(Text.literal(lines[this.getRandom().nextInt(lines.length)]), false);
                SimpleMerchant merchant = new SimpleMerchant(player) {
                    @Override
                    public int getExperience() {
                        return BaseFrontierNpc.this.npcXp;
                    }

                    @Override
                    public boolean isLeveledMerchant() {
                        return true;
                    }

                    @Override
                    public void trade(TradeOffer offer) {
                        super.trade(offer);
                        BaseFrontierNpc.this.onTradeCompleted(player, offer);
                    }
                };
                merchant.setOffersFromServer(buildOffersForCurrentLevel());
                merchant.sendOffers(player, getNpcTitle(), this.npcLevel);
                return ActionResult.CONSUME;
            }
            return ActionResult.SUCCESS;
        }
    }

    // 1. Wandering Artificer (流浪魔导工匠 — 4-tier progressive unlocking, Neon Cat Bell at Lv4 Master!)
    public static class WanderingArtificerEntity extends BaseFrontierNpc {
        public WanderingArtificerEntity(EntityType<? extends PathAwareEntity> type, World world) { super(type, world); }

        @Override
        protected void equipVisualGear() {
            setNonDroppingGear(EquipmentSlot.MAINHAND, new ItemStack(AetherCoreMod.ASH_IRON_HAMMER));
        }

        @Override protected Text getNpcTitle() { return Text.literal("§6流浪魔导工匠"); }
        @Override protected String[] getGreetings() {
            return new String[]{
                    "§6[流浪魔导工匠] §f先熔炉烧红铜胚/灰铁胚，再放入淬火水槽或装水炼药锅淬火，这才是真正的中世纪锻造！",
                    "§6[流浪魔导工匠] §f装备快坏了别扔，对着魔导修补台潜行右键能一键全修！",
                    "§6[流浪魔导工匠] §f多跟我做几笔生意提升信任等级，我就把压箱底的大师货拿出来给你看！"
            };
        }

        @Override
        protected void addOffersForTier(TradeOfferList list, int tier) {
            switch (tier) {
                case 1 -> {
                    list.add(new TradeOffer(new ItemStack(Items.COPPER_INGOT, 12), new ItemStack(Items.EMERALD, 2), 16, 2, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.COAL, 16), new ItemStack(Items.EMERALD, 2), 16, 2, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 3), new ItemStack(AetherCoreMod.QUENCHING_TROUGH, 1), 6, 3, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 3), new ItemStack(AetherCoreMod.WAYSTONE_SCROLL, 2), 16, 2, 0.05f));
                }
                case 2 -> {
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 3), new ItemStack(AetherCoreMod.ARCANE_AMBER, 2), 12, 3, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 6), new ItemStack(AetherCoreMod.COPPER_GREATAXE, 1), 4, 4, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 7), new ItemStack(AetherCoreMod.ASH_IRON_SPEAR, 1), 4, 4, 0.05f));
                }
                case 3 -> {
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 10), new ItemStack(AetherTechMod.REPAIR_PEDESTAL, 1), 4, 5, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 10), new ItemStack(AetherTechMod.AETHER_XP_OBELISK, 1), 4, 5, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 12), new ItemStack(AetherTechMod.GRAPPLING_HOOK, 1), 4, 6, 0.05f));
                    list.add(new TradeOffer(new ItemStack(AetherCoreMod.CRIMSON_SHARD, 2), new ItemStack(Items.EMERALD, 5), 12, 4, 0.05f));
                }
                case 4 -> {
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 14), new ItemStack(AetherCoreMod.AETHER_WAYSTONE, 1), 4, 8, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 14), new ItemStack(AetherTechMod.ORE_SCANNER, 1), 4, 8, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 16), new ItemStack(AetherCoreMod.AETHER_SHARD, 4), new ItemStack(AetherCoreMod.NEON_CAT_BELL, 1), 1, 12, 0.05f));
                }
            }
        }
    }

    // 2. Frontier Ranger (边境斥候 — 4-tier progressive unlocking)
    public static class FrontierRangerEntity extends BaseFrontierNpc {
        public FrontierRangerEntity(EntityType<? extends PathAwareEntity> type, World world) { super(type, world); }

        @Override
        protected void equipVisualGear() {
            setNonDroppingGear(EquipmentSlot.MAINHAND, new ItemStack(AetherCoreMod.ASH_IRON_SPEAR));
            setNonDroppingGear(EquipmentSlot.HEAD, new ItemStack(WildsPerilMod.EXPLORER_HOOD));
            setNonDroppingGear(EquipmentSlot.CHEST, new ItemStack(WildsPerilMod.EXPLORER_TUNIC));
        }

        @Override protected Text getNpcTitle() { return Text.literal("§a边境斥候"); }
        @Override protected String[] getGreetings() {
            return new String[]{
                    "§a[边境斥候] §f野外入夜后暗影潜行者很猖獗，记得带上提灯、绷带和香料肉干！",
                    "§a[边境斥候] §f有怪物靠近营地交给我来清，你专心整备装备就行。",
                    "§a[边境斥候] §f先从基础补给换起，等成为老兵/大师级伙伴，我再把跨维度护符交给你！"
            };
        }

        @Override
        protected void initGoals() {
            super.initGoals();
            this.goalSelector.add(1, new MeleeAttackGoal(this, 1.15, true));
            this.targetSelector.add(1, new RevengeGoal(this));
            this.targetSelector.add(2, new ActiveTargetGoal<>(this, HostileEntity.class, true));
        }

        @Override
        protected void addOffersForTier(TradeOfferList list, int tier) {
            switch (tier) {
                case 1 -> {
                    list.add(new TradeOffer(new ItemStack(Items.ROTTEN_FLESH, 16), new ItemStack(Items.EMERALD, 2), 16, 2, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.BONE, 12), new ItemStack(Items.EMERALD, 2), 16, 2, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 2), new ItemStack(WildsPerilMod.SPICED_JERKY, 4), 16, 2, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 3), new ItemStack(WildsPerilMod.BLEED_BANDAGE, 4), 16, 2, 0.05f));
                }
                case 2 -> {
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 4), new ItemStack(WildsPerilMod.AMBER_TONIC, 2), 12, 3, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 5), new ItemStack(AetherCoreMod.FRONTIER_COMPASS, 1), 6, 4, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 6), new ItemStack(AetherCoreMod.EXPLORER_LANTERN, 1), 6, 4, 0.05f));
                }
                case 3 -> {
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 9), new ItemStack(WildsPerilMod.FRONTIER_BRAZIER, 1), 4, 5, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 8), new ItemStack(WildsPerilMod.AETHER_FLASK, 1), 4, 5, 0.05f));
                    list.add(new TradeOffer(new ItemStack(WildsPerilMod.SHADOW_SINEW, 2), new ItemStack(Items.EMERALD, 4), 12, 4, 0.05f));
                    list.add(new TradeOffer(new ItemStack(WildsPerilMod.VENOMOUS_GLAND, 2), new ItemStack(Items.EMERALD, 5), 12, 4, 0.05f));
                    list.add(new TradeOffer(new ItemStack(WildsPerilMod.SHADOW_SINEW, 3), new ItemStack(AetherCoreMod.RALLY_FLARE, 4), 12, 4, 0.05f));
                }
                case 4 -> {
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 12), new ItemStack(AetherCoreMod.WIND_AMBER_CHARM, 1), 3, 8, 0.05f));
                    list.add(new TradeOffer(new ItemStack(WildsPerilMod.CINDER_CORE, 2), new ItemStack(Items.EMERALD, 6), new ItemStack(AetherCoreMod.NETHER_STRIDE_CHARM, 1), 3, 10, 0.05f));
                }
            }
        }
    }

    // 3. Arcane Scholar (秘典学者 — 4-tier progressive unlocking)
    public static class ArcaneScholarEntity extends BaseFrontierNpc {
        public ArcaneScholarEntity(EntityType<? extends PathAwareEntity> type, World world) { super(type, world); }

        @Override
        protected void equipVisualGear() {
            setNonDroppingGear(EquipmentSlot.MAINHAND, new ItemStack(ArcaneForgeMod.ARCANE_WAND));
        }

        @Override protected Text getNpcTitle() { return Text.literal("§d秘典学者"); }
        @Override protected String[] getGreetings() {
            return new String[]{
                    "§d[秘典学者] §f符文祭坛需要四座魔力柱共鸣；所有特殊材料的获取途径都写在新版图文《苍穹秘典》里！",
                    "§d[秘典学者] §f如果还没看懂仪式配方，随时可以用一本书跟我换《苍穹秘典》。",
                    "§d[秘典学者] §f逐步累积交易经验晋升等级后，我会开放苍穹锭与虚空护符的秘藏兑换。"
            };
        }

        @Override
        protected void addOffersForTier(TradeOfferList list, int tier) {
            switch (tier) {
                case 1 -> {
                    list.add(new TradeOffer(new ItemStack(Items.BOOK, 1), new ItemStack(AetherCoreMod.AETHER_CODEX, 1), 8, 2, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.AMETHYST_SHARD, 4), new ItemStack(AetherCoreMod.ARCANE_AMBER, 3), 16, 2, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.LAPIS_LAZULI, 12), new ItemStack(AetherCoreMod.AETHER_SHARD, 3), 16, 2, 0.05f));
                }
                case 2 -> {
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 5), new ItemStack(ArcaneForgeMod.ARCANE_WAND, 1), 6, 4, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 9), new ItemStack(AetherCoreMod.AMBER_SPELLBLADE, 1), 4, 5, 0.05f));
                }
                case 3 -> {
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 8), new ItemStack(AetherCoreMod.VOIDGLASS_SHARD, 2), 10, 5, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 12), new ItemStack(ArcaneForgeMod.RUNIC_CATALYST, 1), 8, 6, 0.05f));
                    list.add(new TradeOffer(new ItemStack(Items.EMERALD, 14), new ItemStack(AetherCoreMod.AETHER_WARD_CHARM, 1), 3, 7, 0.05f));
                }
                case 4 -> {
                    list.add(new TradeOffer(new ItemStack(AetherCoreMod.CRIMSON_SHARD, 4), new ItemStack(AetherCoreMod.AETHERIUM_INGOT, 1), 6, 8, 0.05f));
                    list.add(new TradeOffer(new ItemStack(AetherCoreMod.VOIDGLASS_SHARD, 6), new ItemStack(Items.EMERALD, 8), new ItemStack(AetherCoreMod.VOID_ANCHOR_CHARM, 1), 3, 12, 0.05f));
                }
            }
        }
    }
}
