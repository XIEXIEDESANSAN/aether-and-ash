package com.aetherash.relic;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.Blocks;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Heightmap;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Round 2 (Tasks 07-12): Playable non-OP frontline encounter "Who Gets the Iron" (铁送给谁).
 * - Location: (0, y, 48) in Ashen Frontier (48 blocks south of Rift Key landing platform).
 * - Human supply point: (-16, y, 48) | Central flag: (0, y, 48) | Ash supply point: (16, y, 48).
 * - Shared iron delivery logic with /frontier supply, preview-then-confirm, anti-double-click,
 *   atomic concurrency lock, capped directional reinforcements, 15s flag capture with pause/decay/timeout,
 *   and restart-safe result writeback into FrontierSandboxState & FrontierWarMapItem.
 */
public class FrontierEncounterManager {
    public static final int ARENA_X = 0;
    public static final int ARENA_Z = 48;
    public static final int HUMAN_SUPPLY_X = -16;
    public static final int ASH_SUPPLY_X = 16;
    public static final int CAPTURE_TARGET_SECONDS = 15;
    public static final int MAX_ENCOUNTER_SECONDS = 180;
    public static final int SUPPLY_IRON_COST = 8;
    public static final int REINFORCEMENT_CAP = 2;

    private static final Set<UUID> CLUE_NOTIFIED = new HashSet<>();
    private static final Map<UUID, Long> PREVIEW_ARM_TICK = new HashMap<>();
    private static final Map<UUID, Integer> PREVIEW_FACTION = new HashMap<>();
    private static final Map<UUID, Long> LAST_COMMIT_TICK = new HashMap<>();

    public static void registerEvents() {
        // Clear distress-clue memory on player death so they can re-read clue after respawning (Task 07)
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayerEntity sp) {
                CLUE_NOTIFIED.remove(sp.getUuid());
            }
        });

        // Physical supply banner interaction for non-OP survival players (Tasks 08 & 09)
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (world.isClient || hand != Hand.MAIN_HAND || !(world instanceof ServerWorld sw) || !(player instanceof ServerPlayerEntity sp)) {
                return ActionResult.PASS;
            }
            if (!sw.getRegistryKey().equals(FrontierDimensionManager.ASHEN_FRONTIER_KEY)) {
                return ActionResult.PASS;
            }
            BlockPos pos = hitResult.getBlockPos();
            int fIdx = matchSupplyPointFaction(pos);
            if (fIdx < 0) return ActionResult.PASS;

            handleSupplyPointInteract(sw, sp, fIdx);
            return ActionResult.SUCCESS;
        });
    }

    public static void clearSessionCaches() {
        CLUE_NOTIFIED.clear();
        PREVIEW_ARM_TICK.clear();
        PREVIEW_FACTION.clear();
        LAST_COMMIT_TICK.clear();
    }

    private static int matchSupplyPointFaction(BlockPos pos) {
        if (Math.abs(pos.getZ() - ARENA_Z) <= 2) {
            if (Math.abs(pos.getX() - HUMAN_SUPPLY_X) <= 2) return FrontierSandboxState.IDX_HUMAN;
            if (Math.abs(pos.getX() - ASH_SUPPLY_X) <= 2) return FrontierSandboxState.IDX_ASH;
        }
        return -1;
    }

    /**
     * Task 07: Show ignorable distress clue once per session near Ashen Frontier entry.
     */
    public static void notifyEntryClue(ServerPlayerEntity sp, ServerWorld frontier) {
        if (!CLUE_NOTIFIED.add(sp.getUuid())) return;
        FrontierSandboxState st = FrontierSandboxState.get(frontier);
        if (st.encounterPhase == 2) {
            sp.sendMessage(Text.literal("§7[边疆前线战报] 上次遭遇已结束：" + st.lastEncounterSummary
                    + " §7（随时右键【边疆裂隙之钥】可返回主世界）"), false);
            return;
        }
        sp.sendMessage(Text.literal("§6[前线求援线索] §f正南约 §e48 格 (0, 48) §f处，§b人类边境领 §f与 §c灰烬氏族 §f正在争夺中立旗区！"), false);
        sp.sendMessage(Text.literal("§7你可以带 §f8 铁锭 §7前往西侧蓝旗(-16,48)或东侧红旗(16,48)交付军需改变战局，也可直接旁观或忽略；随时右键【边疆裂隙之钥】撤离。"), false);
    }

    /**
     * Shared atomic iron consumption & shared reputation grant (Tasks 08 & 19).
     */
    public static boolean consumeIronAndGrantSupply(ServerWorld sw, ServerPlayerEntity sp, int factionIdx) {
        int owned = sp.getInventory().count(Items.IRON_INGOT);
        if (owned < SUPPLY_IRON_COST) {
            return false;
        }
        int rem = SUPPLY_IRON_COST;
        for (int i = 0; i < sp.getInventory().size() && rem > 0; i++) {
            ItemStack stck = sp.getInventory().getStack(i);
            if (stck.isOf(Items.IRON_INGOT)) {
                int take = Math.min(rem, stck.getCount());
                stck.decrement(take);
                rem -= take;
            }
        }
        FrontierSandboxState st = FrontierSandboxState.get(sw);
        FrontierSandboxState.FactionData f = st.factions[factionIdx];
        f.resources = Math.min(120.0f, f.resources + 25.0f);
        f.army = Math.min(120.0f, f.army + 4.0f);
        f.playerReputation = Math.min(100, f.playerReputation + 15);
        st.markDirty();

        switch (f.index) {
            case FrontierSandboxState.IDX_DWARF -> sp.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 2400, 0));
            case FrontierSandboxState.IDX_ELF -> sp.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 2400, 0));
            case FrontierSandboxState.IDX_ASH -> sp.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 2400, 0));
            default -> sp.addStatusEffect(new StatusEffectInstance(StatusEffects.HERO_OF_THE_VILLAGE, 2400, 0));
        }
        String tradeMsg = FrontierLeaderManager.onPlayerSuppliedFaction(st, factionIdx);
        if (!tradeMsg.isEmpty()) {
            sp.sendMessage(Text.literal(tradeMsg), false);
        }
        return true;
    }

    private static void handleSupplyPointInteract(ServerWorld sw, ServerPlayerEntity sp, int factionIdx) {
        long now = sw.getTime();
        Long lastCommit = LAST_COMMIT_TICK.get(sp.getUuid());
        if (lastCommit != null && now - lastCommit < 20L) {
            return; // Anti-double-click guard (Task 08)
        }

        FrontierSandboxState st = FrontierSandboxState.get(sw);
        FrontierSandboxState.FactionData f = st.factions[factionIdx];
        FrontierSandboxState.FactionData rival = st.factions[factionIdx == FrontierSandboxState.IDX_HUMAN
                ? FrontierSandboxState.IDX_ASH : FrontierSandboxState.IDX_HUMAN];

        if (st.encounterPhase == 2) {
            sp.sendMessage(Text.literal("§7[前线军需点] 本次前线遭遇已结算：" + st.lastEncounterSummary), false);
            return;
        }
        if (st.encounterSupplyChoice != -1) {
            String chosenName = st.factions[st.encounterSupplyChoice].displayName;
            sp.sendMessage(Text.literal("§e[军需已锁定] §f本次遭遇军需已由 §f" + st.encounterSupplierName
                    + " §f交付给 " + st.factions[st.encounterSupplyChoice].colorCode + chosenName
                    + "§f，你的铁锭未扣除。"), false);
            return;
        }

        int ownedIron = sp.getInventory().count(Items.IRON_INGOT);
        Long armedAt = PREVIEW_ARM_TICK.get(sp.getUuid());
        Integer armedFac = PREVIEW_FACTION.get(sp.getUuid());
        boolean isConfirmedSecondClick = armedAt != null && armedFac != null
                && armedFac == factionIdx && (now - armedAt) <= 100L && (now - armedAt) >= 4L;

        if (!isConfirmedSecondClick || ownedIron < SUPPLY_IRON_COST) {
            PREVIEW_ARM_TICK.put(sp.getUuid(), now);
            PREVIEW_FACTION.put(sp.getUuid(), factionIdx);
            sp.sendMessage(Text.literal("§6[军需预览] §f目标阵营：" + f.colorCode + f.displayName
                    + " §7| 当前全服共享声望：§e" + f.playerReputation + " §7→ 预计 §a+15§7（全服共享，≥30免遭该族主动攻击）"), false);
            sp.sendMessage(Text.literal("§c[代价提示] §f确认交付 8 铁锭后，" + rival.colorCode + rival.displayName
                    + " §f将失去本次援军机会，且全服本次遭遇仅产生唯一结果！"), false);
            if (ownedIron < SUPPLY_IRON_COST) {
                sp.sendMessage(Text.literal("§e背包铁锭不足（当前 §f" + ownedIron + "/8§e，支持多组累计；未扣除任何物品）。"), false);
            } else {
                sp.sendMessage(Text.literal("§a5 秒内再次右键此军需点即可确认交付 8 铁锭并召唤援军！"), false);
            }
            return;
        }

        // Atomic commit on server thread: only the first winner pays & triggers reinforcements (Task 09)
        if (!consumeIronAndGrantSupply(sw, sp, factionIdx)) {
            sp.sendMessage(Text.literal("§e背包铁锭不足 8 个，未扣除。"), false);
            return;
        }
        LAST_COMMIT_TICK.put(sp.getUuid(), now);
        PREVIEW_ARM_TICK.remove(sp.getUuid());
        PREVIEW_FACTION.remove(sp.getUuid());

        st.encounterSupplyChoice = factionIdx;
        st.encounterSupplierName = sp.getName().getString();
        if (st.encounterPhase == 0) {
            startEncounter(sw, st);
        }
        st.markDirty();

        spawnDirectionalReinforcements(sw, st, factionIdx);
        for (ServerPlayerEntity p : sw.getPlayers()) {
            p.sendMessage(Text.literal("§6[铁送给谁] §f" + sp.getName().getString() + " 将 8 铁锭交付给了 "
                    + f.colorCode + f.displayName + "§f！" + rival.colorCode + rival.displayName + " §7失去了本次援军机会。"), false);
        }
    }

    /**
     * Task 10: Spawn capped (2 units) reinforcements from visible flank direction without force-loading chunks.
     */
    private static void spawnDirectionalReinforcements(ServerWorld sw, FrontierSandboxState st, int factionIdx) {
        int flankX = (factionIdx == FrontierSandboxState.IDX_HUMAN) ? -28 : 28;
        BlockPos checkPos = new BlockPos(flankX, 70, ARENA_Z);
        if (!sw.isChunkLoaded(checkPos)) {
            RelicRuinMod.LOGGER.info("[FrontierEncounter] Reinforcement chunk ({},{}) unloaded; skipping without force-load.", flankX, ARENA_Z);
            return;
        }
        int flankY = Math.max(64, sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, flankX, ARENA_Z));
        boolean isHuman = (factionIdx == FrontierSandboxState.IDX_HUMAN);
        String dirText = isHuman ? "西侧 (-28, 48)" : "东侧 (28, 48)";
        String flagText = isHuman ? "§b蓝旗援军" : "§c红旗援军";

        for (int i = 0; i < REINFORCEMENT_CAP; i++) {
            TacticalSquadEntity unit = FrontierDimensionManager.createSquadForFaction(sw, factionIdx);
            if (unit != null) {
                unit.refreshPositionAndAngles(flankX + 0.5, flankY, ARENA_Z - 1 + i * 2 + 0.5, isHuman ? -90 : 90, 0);
                unit.configureFactionTier(Math.max(2, st.factions[factionIdx].getEvolutionTier()), st.getDominantCounterTag());
                sw.spawnEntity(unit);
            }
        }
        for (int y = 0; y < 12; y++) {
            sw.spawnParticles(isHuman ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME,
                    flankX + 0.5, flankY + y * 0.8, ARENA_Z + 0.5, 6, 0.3, 0.2, 0.3, 0.02);
        }
        sw.playSound(null, new BlockPos(flankX, flankY, ARENA_Z), SoundEvents.ENTITY_EVOKER_PREPARE_ATTACK, SoundCategory.HOSTILE, 1.0f, 1.0f);
        for (ServerPlayerEntity p : sw.getPlayers()) {
            p.sendMessage(Text.literal(flagText + " §f正从 " + dirText + " 切入战场（限额 " + REINFORCEMENT_CAP + " 名）！"), false);
        }
    }

    public static void ensureArenaMarkers(ServerWorld sw) {
        if (!sw.isChunkLoaded(new BlockPos(ARENA_X, 70, ARENA_Z))) return;
        placeBannerPlinth(sw, HUMAN_SUPPLY_X, ARENA_Z, Blocks.STONE_BRICKS.getDefaultState(), Blocks.BLUE_BANNER.getDefaultState());
        placeBannerPlinth(sw, ASH_SUPPLY_X, ARENA_Z, Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState(), Blocks.RED_BANNER.getDefaultState());

        FrontierSandboxState st = FrontierSandboxState.get(sw);
        var flagState = switch (st.encounterWinner) {
            case FrontierSandboxState.IDX_HUMAN -> Blocks.BLUE_BANNER.getDefaultState();
            case FrontierSandboxState.IDX_ASH -> Blocks.RED_BANNER.getDefaultState();
            default -> (st.encounterPhase == 2 ? Blocks.GRAY_BANNER.getDefaultState() : Blocks.WHITE_BANNER.getDefaultState());
        };
        placeBannerPlinth(sw, ARENA_X, ARENA_Z, Blocks.CHISELED_STONE_BRICKS.getDefaultState(), flagState);
    }

    private static void placeBannerPlinth(ServerWorld sw, int x, int z, net.minecraft.block.BlockState base, net.minecraft.block.BlockState banner) {
        BlockPos check = new BlockPos(x, 70, z);
        if (!sw.isChunkLoaded(check)) return;
        int y = Math.max(64, sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z));
        BlockPos basePos = new BlockPos(x, y - 1, z);
        BlockPos bannerPos = new BlockPos(x, y, z);
        if (sw.getBlockEntity(basePos) == null) sw.setBlockState(basePos, base, 3);
        if (sw.getBlockState(bannerPos).isAir() || sw.getBlockState(bannerPos).isOf(Blocks.WHITE_BANNER)
                || sw.getBlockState(bannerPos).isOf(Blocks.BLUE_BANNER)
                || sw.getBlockState(bannerPos).isOf(Blocks.RED_BANNER)
                || sw.getBlockState(bannerPos).isOf(Blocks.GRAY_BANNER)) {
            sw.setBlockState(bannerPos, banner, 3);
        }
    }

    public static void startEncounter(ServerWorld sw, FrontierSandboxState st) {
        ensureArenaMarkers(sw);
        st.encounterPhase = 1;
        st.encounterCaptureProgress = 0;
        st.encounterElapsedSeconds = 0;
        st.encounterWinner = -1;
        st.encounterRewardApplied = false;
        if (!st.areHostile(FrontierSandboxState.IDX_HUMAN, FrontierSandboxState.IDX_ASH)) {
            st.setRelation(FrontierSandboxState.IDX_HUMAN, FrontierSandboxState.IDX_ASH, -0.60f);
        }
        st.markDirty();

        // Spawn balanced 3v3 baseline clash (spectating leaves it 3v3 with zero reinforcements)
        for (int i = 0; i < 3; i++) {
            spawnBaselineUnit(sw, FrontierSandboxState.IDX_HUMAN, -10, ARENA_Z - 2 + i * 2, st);
            spawnBaselineUnit(sw, FrontierSandboxState.IDX_ASH, 10, ARENA_Z - 2 + i * 2, st);
        }
        for (ServerPlayerEntity p : sw.getPlayers()) {
            p.sendMessage(Text.literal("§6[前线遭遇打响] §b人类边境领 §f与 §c灰烬氏族 §f已在中立旗区 (0, 48) 接敌！独占旗区 15 秒即可夺旗。"), false);
        }
    }

    private static void spawnBaselineUnit(ServerWorld sw, int fIdx, int x, int z, FrontierSandboxState st) {
        if (!sw.isChunkLoaded(new BlockPos(x, 70, z))) return;
        int y = Math.max(64, sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z));
        TacticalSquadEntity u = FrontierDimensionManager.createSquadForFaction(sw, fIdx);
        if (u != null) {
            u.refreshPositionAndAngles(x + 0.5, y, z + 0.5, fIdx == 0 ? -90 : 90, 0);
            u.configureFactionTier(Math.max(2, st.factions[fIdx].getEvolutionTier()), st.getDominantCounterTag());
            sw.spawnEntity(u);
        }
    }

    /**
     * Called every 20 ticks (1 second) from FrontierDimensionManager.
     */
    public static void tickOneSecond(ServerWorld frontier) {
        if (frontier.getPlayers().isEmpty()) return;
        FrontierSandboxState st = FrontierSandboxState.get(frontier);

        for (ServerPlayerEntity p : frontier.getPlayers()) {
            // Entry distress clue near (0, y, 0)
            if (p.squaredDistanceTo(0.5, p.getY(), 0.5) < 20.0 * 20.0) {
                notifyEntryClue(p, frontier);
            }
            // Prepare arena banners & trigger baseline clash when approaching (0, y, 48)
            if (p.squaredDistanceTo(ARENA_X + 0.5, p.getY(), ARENA_Z + 0.5) < 38.0 * 38.0) {
                ensureArenaMarkers(frontier);
                if (st.encounterPhase == 0) {
                    startEncounter(frontier, st);
                }
            }
        }

        if (st.encounterPhase != 1) return;
        if (!frontier.isChunkLoaded(new BlockPos(ARENA_X, 70, ARENA_Z))) return;

        st.encounterElapsedSeconds++;
        int flagY = Math.max(64, frontier.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, ARENA_X, ARENA_Z));
        Box flagZone = new Box(ARENA_X - 8, flagY - 4, ARENA_Z - 8, ARENA_X + 9, flagY + 6, ARENA_Z + 9);

        List<TacticalSquadEntity> inZone = frontier.getEntitiesByClass(
                TacticalSquadEntity.class, flagZone, e -> e.isAlive() && !e.isSkirmishMock());
        int humanCnt = 0;
        int ashCnt = 0;
        for (TacticalSquadEntity e : inZone) {
            if (e.getFactionIndex() == FrontierSandboxState.IDX_HUMAN) humanCnt++;
            else if (e.getFactionIndex() == FrontierSandboxState.IDX_ASH) ashCnt++;
        }

        String statusBar;
        if (humanCnt > 0 && ashCnt == 0) {
            st.encounterCaptureProgress = Math.min(CAPTURE_TARGET_SECONDS, st.encounterCaptureProgress + 1);
            frontier.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, ARENA_X + 0.5, flagY + 1.5, ARENA_Z + 0.5, 4, 0.3, 0.4, 0.3, 0.01);
            statusBar = "§b人类夺旗中 " + st.encounterCaptureProgress + "/" + CAPTURE_TARGET_SECONDS + "s";
        } else if (ashCnt > 0 && humanCnt == 0) {
            st.encounterCaptureProgress = Math.max(-CAPTURE_TARGET_SECONDS, st.encounterCaptureProgress - 1);
            frontier.spawnParticles(ParticleTypes.FLAME, ARENA_X + 0.5, flagY + 1.5, ARENA_Z + 0.5, 4, 0.3, 0.4, 0.3, 0.01);
            statusBar = "§c灰烬夺旗中 " + (-st.encounterCaptureProgress) + "/" + CAPTURE_TARGET_SECONDS + "s";
        } else if (humanCnt > 0 && ashCnt > 0) {
            statusBar = "§e旗区交战中（进度暂停：" + st.encounterCaptureProgress + "）";
        } else {
            if (st.encounterCaptureProgress > 0) st.encounterCaptureProgress--;
            else if (st.encounterCaptureProgress < 0) st.encounterCaptureProgress++;
            statusBar = "§7旗区无人（进度回退：" + st.encounterCaptureProgress + "）";
        }

        for (ServerPlayerEntity p : frontier.getPlayers()) {
            if (p.squaredDistanceTo(ARENA_X + 0.5, p.getY(), ARENA_Z + 0.5) < 55.0 * 55.0) {
                p.sendMessage(Text.literal("§6[夺旗战] " + statusBar + " §7| 剩余 "
                        + Math.max(0, MAX_ENCOUNTER_SECONDS - st.encounterElapsedSeconds) + "s"), true);
            }
        }

        if (st.encounterCaptureProgress >= CAPTURE_TARGET_SECONDS) {
            resolveEncounter(frontier, st, FrontierSandboxState.IDX_HUMAN);
        } else if (st.encounterCaptureProgress <= -CAPTURE_TARGET_SECONDS) {
            resolveEncounter(frontier, st, FrontierSandboxState.IDX_ASH);
        } else if (st.encounterElapsedSeconds >= MAX_ENCOUNTER_SECONDS) {
            resolveEncounter(frontier, st, -1); // Timeout draw
        } else {
            st.markDirty();
        }
    }

    private static void resolveEncounter(ServerWorld sw, FrontierSandboxState st, int winnerIdx) {
        st.encounterPhase = 2;
        st.encounterWinner = winnerIdx;

        String supplyStr = (st.encounterSupplyChoice == -1)
                ? "旁观(无援军)"
                : (st.encounterSupplierName + "→" + st.factions[st.encounterSupplyChoice].displayName);
        String winStr;
        if (!st.encounterRewardApplied && (winnerIdx == FrontierSandboxState.IDX_HUMAN || winnerIdx == FrontierSandboxState.IDX_ASH)) {
            FrontierSandboxState.FactionData win = st.factions[winnerIdx];
            float before = win.resources;
            win.resources = Math.min(120.0f, win.resources + 30.0f);
            float gained = win.resources - before;
            win.territory = Math.min(14.0f, win.territory + 1.0f);
            st.encounterRewardApplied = true;
            winStr = win.displayName + "夺旗胜(资源+" + Math.round(gained) + ")";
        } else {
            st.encounterRewardApplied = true;
            winStr = "超时平局(资源+0)";
        }

        st.lastEncounterSummary = "第" + st.encounterId + "次遭遇 | 补给:" + supplyStr + " | 结果:" + winStr;
        st.markDirty();
        ensureArenaMarkers(sw);

        for (ServerPlayerEntity p : sw.getPlayers()) {
            p.sendMessage(Text.literal("§6[前线遭遇结算] §f" + st.lastEncounterSummary + " §7（已写入边疆战局沙盘图）"), false);
        }
    }

    public static void resetEncounter(ServerWorld frontier) {
        FrontierSandboxState st = FrontierSandboxState.get(frontier);
        st.encounterId++;
        st.encounterPhase = 0;
        st.encounterSupplyChoice = -1;
        st.encounterSupplierName = "";
        st.encounterCaptureProgress = 0;
        st.encounterElapsedSeconds = 0;
        st.encounterWinner = -1;
        st.encounterRewardApplied = false;
        st.markDirty();
        CLUE_NOTIFIED.clear();
        ensureArenaMarkers(frontier);
    }
}
