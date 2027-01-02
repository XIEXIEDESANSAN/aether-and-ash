package com.aetherash.relic;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class FrontierItems {
    public static class FrontierRiftKeyItem extends Item {
        public FrontierRiftKeyItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw && user instanceof ServerPlayerEntity sp) {
                if (sp.getItemCooldownManager().isCoolingDown(this)) return TypedActionResult.fail(stack);

                if (sw.getRegistryKey().equals(FrontierDimensionManager.ASHEN_FRONTIER_KEY)) {
                    ServerWorld overworld = sw.getServer().getOverworld();
                    BlockPos spawn = overworld.getSpawnPos();
                    sp.teleport(overworld, spawn.getX() + 0.5, spawn.getY() + 1.0, spawn.getZ() + 0.5, sp.getYaw(), sp.getPitch());
                    sp.sendMessage(Text.literal("§b[边疆裂隙之钥] §f已安全返回主世界。"), false);
                } else {
                    ServerWorld frontier = sw.getServer().getWorld(FrontierDimensionManager.ASHEN_FRONTIER_KEY);
                    if (frontier == null) {
                        sp.sendMessage(Text.literal("§c灰烬边疆维度尚未加载，请重启存档后重试。"), false);
                        return TypedActionResult.fail(stack);
                    }
                    int topY = Math.max(66, frontier.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, 0, 0));
                    BlockPos land = new BlockPos(0, topY, 0);
                    FrontierDimensionManager.ensureSafeLandingPlatform(frontier, land);
                    sp.teleport(frontier, 0.5, topY + 0.5, 0.5, sp.getYaw(), sp.getPitch());
                    sp.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 100, 1));
                    frontier.playSound(null, land, SoundEvents.BLOCK_PORTAL_TRAVEL, SoundCategory.PLAYERS, 0.7f, 1.15f);
                    sp.sendMessage(Text.literal("§5[灰烬边疆] §f你踏入了固定边界 (±640) 的四大种族黑暗森林沙盘维度！"), false);
                }
                sp.getItemCooldownManager().set(this, 160);
                return TypedActionResult.success(stack);
            }
            return TypedActionResult.success(stack, world.isClient());
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("§5右键：§f往返【主世界】与【灰烬边疆】(±640四族沙盘维度)"));
        }
    }

    public static class FrontierWarMapItem extends Item {
        public FrontierWarMapItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw && user instanceof ServerPlayerEntity sp) {
                sendWarMapReport(sp, FrontierSandboxState.get(sw));
                return TypedActionResult.success(stack);
            }
            return TypedActionResult.success(stack, world.isClient());
        }

        public static void sendWarMapReport(ServerPlayerEntity sp, FrontierSandboxState st) {
            int resPct = Math.round((st.worldResourcesLeft / Math.max(1.0f, st.maxWorldResources)) * 100f);
            sp.sendMessage(Text.literal("§6=== 灰烬边疆四族沙盘 (第 " + st.simDay + " 日) ==="), false);
            sp.sendMessage(Text.literal("§7世界矿脉剩余: §b" + resPct + "% §7| T4演化反制: §d[" + st.getDominantCounterTag()
                    + "] §8(远" + st.rangedKills + "/高" + st.highGroundKills + "/近" + st.meleeKills + ",每日衰减15%)"
                    + " §7| 待建队列: §f" + StrongholdBuildQueue.pendingCount()), false);
            sp.sendMessage(Text.literal("§7AI便携包状态: §f" + FrontierLeaderManager.getPackStatusSummary()), false);
            sp.sendMessage(Text.literal("§7说明：以下声望均为§e全服共享声望§7（≥30 时该族小队不再主动攻击玩家）。"), false);
            for (FrontierSandboxState.FactionData f : st.factions) {
                String act = DarkForestBrain.ACTION_NAMES[Math.max(0, Math.min(5, f.lastAction))];
                int pIdx = FrontierLeaderManager.clampProfile(f.profileIdx);
                int mIdx = FrontierLeaderManager.clampMandate(f.currentMandate);
                int remDays = Math.max(0, FrontierLeaderManager.TERM_DAYS - (st.simDay - f.termStartDay));
                String leaderTag = (f.leaderName == null || f.leaderName.isEmpty())
                        ? "§7待上任"
                        : ("§f" + f.leaderName + "(" + FrontierLeaderManager.PROFILE_CN[pIdx] + ",余" + remDays + "日)");
                String badge = f.inCrisis ? " §c[危机休养]" : (f.mandateCompleted ? " §a[已成]" : (f.pendingMandate >= 0 ? " §e[拟改策]" : ""));
                sp.sendMessage(Text.literal(String.format("%s%s §fT%d | 兵%.0f 科%.1f 共享声望%d | 策略: §e%s",
                        f.colorCode, f.displayName, f.getEvolutionTier(), f.army, f.tech, f.playerReputation, act)), false);
                sp.sendMessage(Text.literal("  §7领袖: " + leaderTag + " §7| 国策: §d【"
                        + FrontierLeaderManager.MANDATE_CN[mIdx] + "】" + badge), false);
            }
            String dip1 = "§7人-矮:" + FrontierSandboxState.formatDiplomaticTier(st.getRelation(0, 1))
                    + " §7| 人-精:" + FrontierSandboxState.formatDiplomaticTier(st.getRelation(0, 2))
                    + " §7| 人-灰:" + FrontierSandboxState.formatDiplomaticTier(st.getRelation(0, 3));
            String dip2 = "§7矮-精:" + FrontierSandboxState.formatDiplomaticTier(st.getRelation(1, 2))
                    + " §7| 矮-灰:" + FrontierSandboxState.formatDiplomaticTier(st.getRelation(1, 3))
                    + " §7| 精-灰:" + FrontierSandboxState.formatDiplomaticTier(st.getRelation(2, 3));
            sp.sendMessage(Text.literal(dip1), false);
            sp.sendMessage(Text.literal(dip2), false);

            String encLine = switch (st.encounterPhase) {
                case 1 -> "§e争夺中(0,48) §7进度:" + st.encounterCaptureProgress + "/±15s | 剩余:"
                        + Math.max(0, FrontierEncounterManager.MAX_ENCOUNTER_SECONDS - st.encounterElapsedSeconds) + "s";
                case 2 -> "§a已结算 §f" + st.lastEncounterSummary;
                default -> "§7待触发(前往灰烬边疆 0, 48 旗区)";
            };
            sp.sendMessage(Text.literal("§6[前线遭遇·铁送给谁] " + encLine), false);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("§e右键：§f查看四族兵力、五档动态外交、声望与黑暗森林策略"));
        }
    }
}
