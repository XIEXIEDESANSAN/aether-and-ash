package com.aetherash.relic;

import com.aetherash.core.AetherConfig;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Random;

/**
 * Tasks 31-34, 41-44 & 50: In-game 12-day Leader Term + Dynamic Mandate Council + Portable Pack Loader.
 * - Loads optional cloud-trained portable_pack from config/aether-ash-pack/ (6 leader models + mandate_residual_v1.json).
 * - Strictly validates manifest, rule_hash, and 6-leader fingerprint; falls back cleanly to DarkForestBrain + Rule Mandate.
 * - Mirrors Python frontier_java_v1 mandate governance (3-day lock, 15-pt lead x 2 consecutive reviews, crisis forced recover,
 *   ±0.2 bounded action modifier on legal actions only).
 */
public class FrontierLeaderManager {
    public static final int TERM_DAYS = 12;
    public static final int MIN_DAYS_IN_POLICY = 3;
    public static final double REQUIRED_LEAD = 15.0;
    public static final int CONSECUTIVE_REVIEWS = 2;
    public static final double ACTION_BONUS = 0.20;

    public static final String[] PROFILE_KEYS = {"balanced", "diplomat", "pioneer", "scholar", "hawk", "warden"};
    public static final String[] PROFILE_CN = {"均衡派", "外交家", "开拓者", "学者", "鹰派", "守成派"};

    public static final String[] MANDATE_KEYS = {"trade", "expand", "research", "retaliate", "recover"};
    public static final String[] MANDATE_CN = {"两族互市", "拓土安民", "重燃熔炉", "边境复仇", "休养生息"};

    // Profile preference matrix over [trade, expand, research, retaliate, recover]
    private static final double[][] PROFILE_MANDATE_PREF = {
            {0.60, 0.65, 0.60, 0.45, 0.55}, // balanced
            {0.95, 0.45, 0.55, 0.15, 0.60}, // diplomat
            {0.45, 0.95, 0.50, 0.40, 0.45}, // pioneer
            {0.55, 0.45, 0.95, 0.20, 0.55}, // scholar
            {0.15, 0.55, 0.50, 0.95, 0.30}, // hawk
            {0.55, 0.40, 0.45, 0.20, 0.95}, // warden
    };

    private static final String[][] LEADER_SURNAMES = {
            {"艾伦", "罗兰", "塞琳", "维克托", "卡斯帕", "莱奥"}, // Human
            {"索林", "巴林", "杜林", "格罗姆", "布朗", "铁须"}, // Dwarf
            {"艾瑞尔", "西尔维", "莱戈", "星语", "月影", "岚风"}, // Elf
            {"卡尔", "烬牙", "莫格", "赤焰", "焦骨", "黑曜"}  // Ash
    };

    private static final DarkForestBrain.ParsedModel[] LOADED_LEADERS = new DarkForestBrain.ParsedModel[6];
    private static boolean packLoadAttempted = false;
    private static int loadedLeaderCount = 0;
    private static String packStatusSummary = "默认规则模式（未检测到 config/aether-ash-pack/）";

    public static synchronized void ensurePackLoaded() {
        if (packLoadAttempted) return;
        reloadPortablePack();
    }

    public static synchronized String reloadPortablePack() {
        packLoadAttempted = true;
        loadedLeaderCount = 0;
        for (int i = 0; i < 6; i++) LOADED_LEADERS[i] = null;
        MandateBrain.resetToRuleBaseline("重新加载便携包前重置");

        Path packDir = FabricLoader.getInstance().getConfigDir().resolve("aether-ash-pack");
        Path manifestPath = packDir.resolve("manifest.json");
        if (!Files.isRegularFile(manifestPath)) {
            packStatusSummary = "默认规则模式（未检测到 config/aether-ash-pack/manifest.json）";
            return packStatusSummary;
        }

        try {
            String mRaw = Files.readString(manifestPath, StandardCharsets.UTF_8);
            JsonObject manifest = JsonParser.parseString(mRaw).getAsJsonObject();
            String ruleHash = manifest.has("rule_hash") ? manifest.get("rule_hash").getAsString() : "";
            String leadersFp = manifest.has("leaders_fingerprint") ? manifest.get("leaders_fingerprint").getAsString() : "";
            boolean useLearnedMandate = manifest.has("use_learned_mandate") && manifest.get("use_learned_mandate").getAsBoolean();

            int okCount = 0;
            for (int i = 0; i < 6; i++) {
                Path lp = packDir.resolve("leaders").resolve(PROFILE_KEYS[i] + ".json");
                if (!Files.isRegularFile(lp)) continue;
                String raw = Files.readString(lp, StandardCharsets.UTF_8);
                String sha = sha256Short(raw);
                try (Reader r = new StringReader(raw)) {
                    LOADED_LEADERS[i] = DarkForestBrain.parseAndValidateExternal(r, lp.getFileName().toString(), sha);
                    okCount++;
                } catch (Exception ex) {
                    RelicRuinMod.LOGGER.warn("[FrontierLeaderManager] 领袖模型 {} 校验失败，将回退通用权重: {}", PROFILE_KEYS[i], ex.getMessage());
                }
            }
            loadedLeaderCount = okCount;

            boolean mandateActive = false;
            Path mp = packDir.resolve("mandate").resolve("mandate_residual_v1.json");
            if (okCount == 6 && useLearnedMandate && Files.isRegularFile(mp)) {
                String rawM = Files.readString(mp, StandardCharsets.UTF_8);
                try (Reader r = new StringReader(rawM)) {
                    mandateActive = MandateBrain.loadFromReader(r, "aether-ash-pack/mandate_residual_v1.json", ruleHash, leadersFp);
                }
            } else if (Files.isRegularFile(mp) && !useLearnedMandate) {
                MandateBrain.resetToRuleBaseline("manifest 建议保留规则版国策");
            } else if (okCount < 6) {
                MandateBrain.resetToRuleBaseline("六领袖模型未全部通过校验(" + okCount + "/6)，暂不激活学习版国策");
            }

            packStatusSummary = "已加载领袖模型 " + okCount + "/6 | 国策引擎: "
                    + (mandateActive ? "§a学习版(mandate_residual_v1)" : "§e规则版(" + MandateBrain.getLastError() + ")");
            RelicRuinMod.LOGGER.info("[FrontierLeaderManager] Portable pack loaded: {}", packStatusSummary);
            return packStatusSummary;
        } catch (Exception e) {
            packStatusSummary = "便携包解析失败，已回退默认规则模式: " + e.getMessage();
            RelicRuinMod.LOGGER.warn("[FrontierLeaderManager] {}", packStatusSummary);
            return packStatusSummary;
        }
    }

    public static String getPackStatusSummary() {
        ensurePackLoaded();
        return packStatusSummary;
    }

    public static int getLoadedLeaderCount() {
        ensurePackLoaded();
        return loadedLeaderCount;
    }

    /**
     * Task 31: Ensures every faction has an initialized leader & handles 12-day term transitions cleanly.
     */
    public static void ensureLeadersAndTransitions(FrontierSandboxState st, long worldSeed, StringBuilder news) {
        boolean anyTransition = false;
        for (FrontierSandboxState.FactionData f : st.factions) {
            if (f.leaderName == null || f.leaderName.isEmpty() || f.termNumber <= 0) {
                drawNewLeader(f, worldSeed, 1, st.simDay);
                int m = pickInitialMandate(st, f);
                f.currentMandate = m;
                f.mandateTarget = pickMandateTarget(st, f, m);
                f.daysInPolicy = 0;
                f.termStartTerritory = f.territory;
                f.termStartTech = f.tech;
                f.mandateProgress = 0;
                f.mandateCompleted = false;
                f.prevArmy = f.army;
                continue;
            }
            if (st.simDay - f.termStartDay >= TERM_DAYS) {
                anyTransition = true;
                String resultTag = f.mandateCompleted ? "达成国策" : "任满卸任";
                f.lastTermSummary = "第" + f.termNumber + "届 " + f.leaderName + "(" + PROFILE_CN[clampProfile(f.profileIdx)]
                        + ") " + MANDATE_CN[clampMandate(f.currentMandate)] + "·" + resultTag;
                int nextTerm = f.termNumber + 1;
                drawNewLeader(f, worldSeed, nextTerm, st.simDay);
                int m = pickInitialMandate(st, f);
                f.currentMandate = m;
                f.mandateTarget = pickMandateTarget(st, f, m);
                f.daysInPolicy = 0;
                f.pendingMandate = -1;
                f.pendingStreak = 0;
                f.inCrisis = false;
                f.crisisRecoveryStreak = 0;
                f.termStartTerritory = f.territory;
                f.termStartTech = f.tech;
                f.mandateProgress = 0;
                f.mandateCompleted = false;
                f.playerTradeBoostMask = 0;
                news.append("§6👑 换届：").append(f.colorCode).append(f.displayName)
                        .append(" §f新任第").append(nextTerm).append("届领袖「").append(f.leaderName)
                        .append("·").append(PROFILE_CN[clampProfile(f.profileIdx)])
                        .append("」，施政国策【").append(MANDATE_CN[m]).append("】！ ");
            }
        }
        // Task 23: Prevent permanent dead-pool lock after long unattended runs via 12-day term vein regen
        if (anyTransition && AetherConfig.get().enableTermVeinRegen && st.worldResourcesLeft < 60.0f) {
            float before = st.worldResourcesLeft;
            st.worldResourcesLeft = Math.min(st.maxWorldResources, st.worldResourcesLeft + 40.0f);
            float added = st.worldResourcesLeft - before;
            if (added > 0.5f) {
                news.append(String.format("§a⛏ 灰烬地脉涌出：公共矿脉再生 +%.0f（当前 %.0f/%.0f）！ ",
                        added, st.worldResourcesLeft, st.maxWorldResources));
            }
        }
    }

    private static void drawNewLeader(FrontierSandboxState.FactionData f, long worldSeed, int termNumber, int simDay) {
        long seed = worldSeed ^ ((long) f.index * 0x9E3779B97F4A7C15L) ^ ((long) termNumber * 0xBF58476D1CE4E5B9L);
        Random r = new Random(seed);
        f.termNumber = termNumber;
        f.termStartDay = simDay;
        f.profileIdx = r.nextInt(6);
        String[] pool = LEADER_SURNAMES[f.index % LEADER_SURNAMES.length];
        f.leaderName = pool[r.nextInt(pool.length)] + "·" + (termNumber % 9 + 1) + "世";
    }

    /**
     * Tasks 41-42 & 50: Daily mandate council before faction action selection.
     */
    public static void runDailyMandateCouncil(FrontierSandboxState st, FrontierSandboxState.FactionData f, StringBuilder news) {
        ensurePackLoaded();
        int pIdx = clampProfile(f.profileIdx);
        int dayInTerm = Math.max(0, st.simDay - f.termStartDay);
        int daysRem = Math.max(1, TERM_DAYS - dayInTerm);
        double regUpkeep = f.army * 0.13 + f.territory * 0.28;
        double supplyDaysNorm = regUpkeep <= 1e-6 ? 1.0 : clip01((f.resources / regUpkeep) / 5.0);
        double armyLoss = (dayInTerm <= 0 || f.prevArmy <= 1e-6) ? 0.0 : clip01(Math.max(0.0, f.prevArmy - f.army) / f.prevArmy);
        double worldStock = st.maxWorldResources <= 0.0f ? 0.0 : clip01(st.worldResourcesLeft / st.maxWorldResources);

        FrontierSandboxState.FactionData rival = st.pickPrimaryRival(f);
        boolean rivalVis = rival.exposure > 0.35f || st.getRelation(f.index, rival.index) < -0.15f;
        double relStrength = (rivalVis && (f.army + rival.army) > 1e-6) ? clip01(f.army / (f.army + rival.army)) : 0.5;
        double techGap = rivalVis ? clip01((rival.tech - f.tech + 8.0) / 16.0) : 0.5;
        int tradePartners = 0;
        for (int j = 0; j < 4; j++) {
            if (j != f.index && st.getRelation(f.index, j) >= 0.20f) tradePartners++;
        }
        double tradeShare = clip01(tradePartners / 3.0);

        // Task 42 Crisis state machine: enter on >=25% loss or resources < 1 day upkeep; exit after 2 days >=3d upkeep
        boolean crisisTrigger = (regUpkeep > 0.0 && f.resources < regUpkeep) || armyLoss >= 0.25 || f.army < 8.0f;
        if (crisisTrigger) {
            f.inCrisis = true;
            f.crisisRecoveryStreak = 0;
        } else if (f.inCrisis) {
            if (f.resources >= regUpkeep * 3.0 && armyLoss < 0.10) {
                f.crisisRecoveryStreak++;
                if (f.crisisRecoveryStreak >= 2) {
                    f.inCrisis = false;
                    f.crisisRecoveryStreak = 0;
                }
            } else {
                f.crisisRecoveryStreak = 0;
            }
        }

        boolean[] legal = new boolean[5];
        double[] scores = new double[5];
        int[] targets = new int[5];

        for (int m = 0; m < 5; m++) {
            targets[m] = pickMandateTarget(st, f, m);
            legal[m] = isMandateLegal(st, f, m, targets[m]);
            if (!legal[m]) {
                scores[m] = Double.NEGATIVE_INFINITY;
                continue;
            }
            double need = 0.0, feas = 0.0, prog = 0.0;
            switch (m) {
                case 0 -> { // trade
                    float r = st.getRelation(f.index, targets[m]);
                    need = clip01(1.0 - tradePartners / 3.0);
                    feas = clip01((r + 1.0) / 2.0);
                    prog = clip01(Math.max(0.0, r + 0.15) / 0.70);
                }
                case 1 -> { // expand
                    need = clip01((14.0 - f.territory) / 12.0);
                    feas = clip01(worldStock * 0.8 + (1.0 - f.exposure) * 0.2);
                    prog = clip01(f.territory / 14.0);
                }
                case 2 -> { // research
                    need = clip01((8.0 - f.tech) / 7.0 * 0.6 + techGap * 0.4);
                    feas = clip01(f.resources / 24.0);
                    prog = clip01((f.tech - 1.0) / 7.0);
                }
                case 3 -> { // retaliate
                    float rel = st.getRelation(f.index, targets[m]);
                    need = clip01(Math.max(0.0, -rel) * 0.65 + (1.0 - worldStock) * 0.35);
                    feas = relStrength;
                    prog = clip01(1.0 - (st.factions[targets[m]].army / 120.0));
                }
                default -> { // recover
                    need = clip01((1.0 - supplyDaysNorm) * 0.55 + f.exposure * 0.25 + armyLoss * 0.20);
                    feas = 1.0;
                    prog = clip01(supplyDaysNorm * 0.6 + (1.0 - f.exposure) * 0.4);
                }
            }
            double pref = PROFILE_MANDATE_PREF[pIdx][m];
            double[] feats = MandateBrain.buildMandateFeatures(
                    pIdx, m, need, feas, pref, prog,
                    f.currentMandate == m, f.daysInPolicy, daysRem,
                    supplyDaysNorm, armyLoss, worldStock, relStrength, techGap, tradeShare
            );
            scores[m] = MandateBrain.scoreCandidate(feats);
        }

        int bestM = 4; // recover fallback
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int m = 0; m < 5; m++) {
            if (!legal[m]) continue;
            if (scores[m] > bestScore + 1e-9 || (Math.abs(scores[m] - bestScore) <= 1e-9 && m == f.currentMandate)) {
                bestScore = scores[m];
                bestM = m;
            }
        }

        int curM = clampMandate(f.currentMandate);
        if (f.inCrisis) {
            if (curM != 4) {
                f.currentMandate = 4;
                f.mandateTarget = -1;
                f.daysInPolicy = 0;
                f.pendingMandate = -1;
                f.pendingStreak = 0;
                news.append("§c⚠ 危机应急：").append(f.colorCode).append(f.displayName)
                        .append(" §f转入【休养生息】！ ");
            }
        } else if (!legal[curM] || (f.mandateCompleted && curM != 4)) {
            f.currentMandate = bestM;
            f.mandateTarget = targets[bestM];
            f.daysInPolicy = 0;
            f.pendingMandate = -1;
            f.pendingStreak = 0;
            f.mandateCompleted = false;
            f.mandateProgress = 0;
        } else if (bestM != curM && f.daysInPolicy >= MIN_DAYS_IN_POLICY && (scores[bestM] - scores[curM]) >= REQUIRED_LEAD) {
            if (f.pendingMandate == bestM) {
                f.pendingStreak++;
            } else {
                f.pendingMandate = bestM;
                f.pendingStreak = 1;
            }
            if (f.pendingStreak >= CONSECUTIVE_REVIEWS) {
                news.append("§e📜 改策生效：").append(f.colorCode).append(f.displayName)
                        .append(" §f由【").append(MANDATE_CN[curM]).append("】改行【").append(MANDATE_CN[bestM]).append("】！ ");
                f.currentMandate = bestM;
                f.mandateTarget = targets[bestM];
                f.daysInPolicy = 0;
                f.pendingMandate = -1;
                f.pendingStreak = 0;
                f.mandateCompleted = false;
                f.mandateProgress = 0;
            } else {
                news.append("§7📣 改策预告：").append(f.colorCode).append(f.displayName)
                        .append(" §7拟次日复议转行【").append(MANDATE_CN[bestM]).append("】（玩家此时送铁可影响判断）。 ");
            }
        } else {
            f.pendingMandate = -1;
            f.pendingStreak = 0;
        }

        f.daysInPolicy++;
        f.prevArmy = f.army;
    }

    /**
     * Task 33 & 43: Selects action using per-profile model (or DarkForestBrain fallback) + bounded ±0.2 mandate modifier.
     */
    public static int selectGuidedAction(FrontierSandboxState st, FrontierSandboxState.FactionData f, double[] obs) {
        ensurePackLoaded();
        int pIdx = clampProfile(f.profileIdx);
        double[] rawLogits = (LOADED_LEADERS[pIdx] != null) ? LOADED_LEADERS[pIdx].logits(obs) : DarkForestBrain.predictLogits(obs);
        if (rawLogits == null) {
            return DarkForestBrain.predictFallback(obs);
        }

        // Normalize raw logits to [0, 1] so ±0.2 mandate bonus has consistent bounded scale (Task 43)
        double minV = rawLogits[0], maxV = rawLogits[0];
        for (int k = 1; k < 6; k++) {
            if (rawLogits[k] < minV) minV = rawLogits[k];
            if (rawLogits[k] > maxV) maxV = rawLogits[k];
        }
        double span = maxV - minV;
        double[] scaled = new double[6];
        for (int k = 0; k < 6; k++) {
            scaled[k] = (span > 1e-6) ? (rawLogits[k] - minV) / span : 0.5;
        }

        // Apply bounded ±0.2 modifier only if current mandate is not already completed
        if (!f.mandateCompleted) {
            int curM = clampMandate(f.currentMandate);
            switch (curM) {
                case 0 -> { scaled[4] += ACTION_BONUS; scaled[5] -= ACTION_BONUS; } // trade
                case 1 -> { scaled[2] += ACTION_BONUS; scaled[0] -= ACTION_BONUS; } // expand
                case 2 -> { scaled[3] += ACTION_BONUS; scaled[5] -= ACTION_BONUS; } // research
                case 3 -> { scaled[5] += ACTION_BONUS; scaled[4] -= ACTION_BONUS; } // retaliate
                default -> { scaled[0] += ACTION_BONUS; scaled[5] -= ACTION_BONUS; } // recover
            }
        }

        int best = 0;
        double bestVal = scaled[0];
        for (int k = 1; k < 6; k++) {
            if (scaled[k] > bestVal) {
                bestVal = scaled[k];
                best = k;
            }
        }
        return best;
    }

    /**
     * Updates mandate progress after daily action settlement (Task 32).
     */
    public static void updateMandateProgress(FrontierSandboxState st, FrontierSandboxState.FactionData f, int executedAct, boolean raidWon, StringBuilder news) {
        if (f.mandateCompleted) return;
        int curM = clampMandate(f.currentMandate);
        boolean completedNow = false;
        switch (curM) {
            case 0 -> { // trade: maintain >=0.20 relation with target for 3 days
                if (f.mandateTarget >= 0 && f.mandateTarget < 4 && st.getRelation(f.index, f.mandateTarget) >= 0.20f) {
                    f.mandateProgress++;
                    if (f.mandateProgress >= 3) completedNow = true;
                } else {
                    f.mandateProgress = 0;
                }
            }
            case 1 -> { // expand: +1.5 territory
                if (f.territory - f.termStartTerritory >= 1.5f) completedNow = true;
            }
            case 2 -> { // research: +1.0 tech
                if (f.tech - f.termStartTech >= 1.0f) completedNow = true;
            }
            case 3 -> { // retaliate: win 1 raid
                if (raidWon) {
                    f.mandateProgress++;
                    completedNow = true;
                }
            }
            default -> { // recover: 3 effective silence days
                if (executedAct == 0) {
                    f.mandateProgress++;
                    if (f.mandateProgress >= 3) completedNow = true;
                }
            }
        }
        if (completedNow) {
            f.mandateCompleted = true;
            news.append("§a🏅 国策达成：").append(f.colorCode).append(f.displayName)
                    .append(" §f领袖「").append(f.leaderName).append("」完成【").append(MANDATE_CN[curM]).append("】！ ");
        }
    }

    /**
     * Task 34: Player supplying both sides of a faction's active trade mandate warms their relation once per term.
     */
    public static String onPlayerSuppliedFaction(FrontierSandboxState st, int suppliedIdx) {
        StringBuilder msg = new StringBuilder();
        for (FrontierSandboxState.FactionData f : st.factions) {
            if (f.currentMandate == 0 && f.mandateTarget >= 0 && f.mandateTarget < 4) {
                if (suppliedIdx == f.index || suppliedIdx == f.mandateTarget) {
                    int bit = (suppliedIdx == f.index) ? 1 : 2;
                    if ((f.playerTradeBoostMask & 4) == 0) {
                        f.playerTradeBoostMask |= bit;
                        if ((f.playerTradeBoostMask & 3) == 3) {
                            f.playerTradeBoostMask |= 4; // once per term
                            st.adjustRelation(f.index, f.mandateTarget, 0.12f);
                            msg.append("§a[互市撮合] §f你向双方交付军需，促成 ").append(f.colorCode).append(f.displayName)
                                    .append(" §f与 ").append(st.factions[f.mandateTarget].colorCode).append(st.factions[f.mandateTarget].displayName)
                                    .append(" §f关系回暖(+0.12)！");
                        }
                    }
                }
            }
        }
        return msg.toString();
    }

    private static int pickInitialMandate(FrontierSandboxState st, FrontierSandboxState.FactionData f) {
        int pIdx = clampProfile(f.profileIdx);
        int bestM = 4;
        double bestPref = -1.0;
        for (int m = 0; m < 5; m++) {
            int t = pickMandateTarget(st, f, m);
            if (isMandateLegal(st, f, m, t) && PROFILE_MANDATE_PREF[pIdx][m] > bestPref) {
                bestPref = PROFILE_MANDATE_PREF[pIdx][m];
                bestM = m;
            }
        }
        return bestM;
    }

    private static int pickMandateTarget(FrontierSandboxState st, FrontierSandboxState.FactionData f, int m) {
        if (m == 0) { // trade: best partner with rel < 0.95
            if (f.currentMandate == 0 && f.mandateTarget >= 0 && f.mandateTarget < 4 && f.mandateTarget != f.index
                    && st.getRelation(f.index, f.mandateTarget) < 0.95f) {
                return f.mandateTarget;
            }
            int best = -1;
            float bestR = -2.0f;
            for (int j = 0; j < 4; j++) {
                if (j == f.index) continue;
                float r = st.getRelation(f.index, j);
                if (r < 0.95f && r > bestR) {
                    bestR = r;
                    best = j;
                }
            }
            return best;
        }
        if (m == 3) { // retaliate
            if (f.currentMandate == 3 && f.mandateTarget >= 0 && f.mandateTarget < 4 && f.mandateTarget != f.index) {
                return f.mandateTarget;
            }
            return st.pickPrimaryRival(f).index;
        }
        return -1;
    }

    private static boolean isMandateLegal(FrontierSandboxState st, FrontierSandboxState.FactionData f, int m, int target) {
        return switch (m) {
            case 0 -> target >= 0 && target < 4;
            case 1 -> st.worldResourcesLeft > 1.0f && f.territory < 13.99f;
            case 2 -> f.tech < 7.99f;
            case 3 -> target >= 0 && f.army >= 8.0f
                    && (st.getRelation(f.index, target) < 0.55f || st.worldResourcesLeft <= st.maxWorldResources * 0.15f);
            default -> true; // recover always legal
        };
    }

    public static int clampProfile(int idx) {
        return Math.max(0, Math.min(5, idx));
    }

    public static int clampMandate(int idx) {
        return Math.max(0, Math.min(4, idx));
    }

    private static double clip01(double v) {
        if (!Double.isFinite(v) || v < 0.0) return 0.0;
        return Math.min(1.0, v);
    }

    private static String sha256Short(String text) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] dig = md.digest(text.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(dig).substring(0, 16);
    }
}
