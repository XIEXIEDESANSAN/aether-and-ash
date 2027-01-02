package com.aetherash.relic;

import com.aetherash.core.AetherConfig;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.PersistentState;

public class FrontierSandboxState extends PersistentState {
    public static final int SCHEMA_VERSION = 1;
    public static final String STATE_KEY = "relic_frontier_sandbox";

    public static final int IDX_HUMAN = 0;
    public static final int IDX_DWARF = 1;
    public static final int IDX_ELF = 2;
    public static final int IDX_ASH = 3;

    public static class FactionData {
        public final int index;
        public String id;
        public String displayName;
        public String colorCode;
        public float territory = 2.5f;
        public float army = 20.0f;
        public float resources = 35.0f;
        public float tech = 1.0f;
        public float exposure = 0.20f;
        public int lastAction = 0;
        public int playerReputation = 0; // Server-wide shared reputation (Task 19)

        // Tasks 31-34 & 41-44: Persistent Leader Term & Dynamic Mandate State (SchemaVersion=1 compatible)
        public String leaderName = "";
        public int profileIdx = 0; // 0..5 (balanced/diplomat/pioneer/scholar/hawk/warden)
        public int termNumber = 0;
        public int termStartDay = 0;
        public int currentMandate = 1; // 0..4 (trade/expand/research/retaliate/recover)
        public int mandateTarget = -1;
        public int daysInPolicy = 0;
        public int pendingMandate = -1;
        public int pendingStreak = 0;
        public boolean inCrisis = false;
        public int crisisRecoveryStreak = 0;
        public float prevArmy = 20.0f;
        public float termStartTerritory = 2.5f;
        public float termStartTech = 1.0f;
        public int mandateProgress = 0;
        public boolean mandateCompleted = false;
        public String lastTermSummary = "";
        public int playerTradeBoostMask = 0;

        public FactionData(int index, String id, String displayName, String colorCode, int initRep) {
            this.index = index;
            this.id = id;
            this.displayName = displayName;
            this.colorCode = colorCode;
            this.playerReputation = initRep;
        }

        public int getEvolutionTier() {
            if (tech >= 4.5f) return 4;
            if (tech >= 3.0f) return 3;
            if (tech >= 1.8f) return 2;
            return 1;
        }

        public float compositePower() {
            return army * (1.0f + tech * 0.4f);
        }

        public NbtCompound toNbt() {
            NbtCompound t = new NbtCompound();
            t.putFloat("Territory", territory);
            t.putFloat("Army", army);
            t.putFloat("Resources", resources);
            t.putFloat("Tech", tech);
            t.putFloat("Exposure", exposure);
            t.putInt("LastAction", lastAction);
            t.putInt("Rep", playerReputation);
            t.putString("LeaderName", leaderName);
            t.putInt("ProfileIdx", profileIdx);
            t.putInt("TermNumber", termNumber);
            t.putInt("TermStartDay", termStartDay);
            t.putInt("CurrentMandate", currentMandate);
            t.putInt("MandateTarget", mandateTarget);
            t.putInt("DaysInPolicy", daysInPolicy);
            t.putInt("PendingMandate", pendingMandate);
            t.putInt("PendingStreak", pendingStreak);
            t.putBoolean("InCrisis", inCrisis);
            t.putInt("CrisisRecoveryStreak", crisisRecoveryStreak);
            t.putFloat("PrevArmy", prevArmy);
            t.putFloat("TermStartTerritory", termStartTerritory);
            t.putFloat("TermStartTech", termStartTech);
            t.putInt("MandateProgress", mandateProgress);
            t.putBoolean("MandateCompleted", mandateCompleted);
            t.putString("LastTermSummary", lastTermSummary);
            t.putInt("PlayerTradeBoostMask", playerTradeBoostMask);
            return t;
        }

        public void fromNbt(NbtCompound t) {
            if (t.contains("Territory", NbtElement.FLOAT_TYPE)) territory = t.getFloat("Territory");
            if (t.contains("Army", NbtElement.FLOAT_TYPE)) army = t.getFloat("Army");
            if (t.contains("Resources", NbtElement.FLOAT_TYPE)) resources = t.getFloat("Resources");
            if (t.contains("Tech", NbtElement.FLOAT_TYPE)) tech = t.getFloat("Tech");
            if (t.contains("Exposure", NbtElement.FLOAT_TYPE)) exposure = t.getFloat("Exposure");
            if (t.contains("LastAction", NbtElement.INT_TYPE)) lastAction = t.getInt("LastAction");
            if (t.contains("Rep", NbtElement.INT_TYPE)) playerReputation = t.getInt("Rep");
            if (t.contains("LeaderName", NbtElement.STRING_TYPE)) leaderName = t.getString("LeaderName");
            if (t.contains("ProfileIdx", NbtElement.INT_TYPE)) profileIdx = t.getInt("ProfileIdx");
            if (t.contains("TermNumber", NbtElement.INT_TYPE)) termNumber = t.getInt("TermNumber");
            if (t.contains("TermStartDay", NbtElement.INT_TYPE)) termStartDay = t.getInt("TermStartDay");
            if (t.contains("CurrentMandate", NbtElement.INT_TYPE)) currentMandate = t.getInt("CurrentMandate");
            if (t.contains("MandateTarget", NbtElement.INT_TYPE)) mandateTarget = t.getInt("MandateTarget");
            if (t.contains("DaysInPolicy", NbtElement.INT_TYPE)) daysInPolicy = t.getInt("DaysInPolicy");
            if (t.contains("PendingMandate", NbtElement.INT_TYPE)) pendingMandate = t.getInt("PendingMandate");
            if (t.contains("PendingStreak", NbtElement.INT_TYPE)) pendingStreak = t.getInt("PendingStreak");
            if (t.contains("InCrisis", NbtElement.BYTE_TYPE)) inCrisis = t.getBoolean("InCrisis");
            if (t.contains("CrisisRecoveryStreak", NbtElement.INT_TYPE)) crisisRecoveryStreak = t.getInt("CrisisRecoveryStreak");
            if (t.contains("PrevArmy", NbtElement.FLOAT_TYPE)) prevArmy = t.getFloat("PrevArmy");
            if (t.contains("TermStartTerritory", NbtElement.FLOAT_TYPE)) termStartTerritory = t.getFloat("TermStartTerritory");
            if (t.contains("TermStartTech", NbtElement.FLOAT_TYPE)) termStartTech = t.getFloat("TermStartTech");
            if (t.contains("MandateProgress", NbtElement.INT_TYPE)) mandateProgress = t.getInt("MandateProgress");
            if (t.contains("MandateCompleted", NbtElement.BYTE_TYPE)) mandateCompleted = t.getBoolean("MandateCompleted");
            if (t.contains("LastTermSummary", NbtElement.STRING_TYPE)) lastTermSummary = t.getString("LastTermSummary");
            if (t.contains("PlayerTradeBoostMask", NbtElement.INT_TYPE)) playerTradeBoostMask = t.getInt("PlayerTradeBoostMask");
        }
    }

    public int simDay = 0;
    public float maxWorldResources = 480.0f;
    public float worldResourcesLeft = 480.0f;
    public float relationHumanAsh = -0.35f;
    public final float[][] relations = new float[4][4];
    public long lastSimWorldDay = -1L;
    public int builtStrongholdMask = 0;

    // Player combat-habit telemetry for T4 Adaptive Commanders (with daily recency decay - Task 20)
    public int rangedKills = 0;
    public int highGroundKills = 0;
    public int meleeKills = 0;

    // Round 2 (Tasks 07-12): "Who Gets the Iron" Frontline Encounter Persistent State
    public int encounterId = 1;
    public int encounterPhase = 0; // 0=READY, 1=ACTIVE, 2=RESOLVED
    public int encounterSupplyChoice = -1; // -1=none/spectate, 0=Human, 3=Ash
    public String encounterSupplierName = "";
    public int encounterCaptureProgress = 0; // -15 (Ash) .. +15 (Human)
    public int encounterElapsedSeconds = 0; // 0..180
    public int encounterWinner = -1; // -1=draw/none, 0=Human, 3=Ash
    public boolean encounterRewardApplied = false;
    public String lastEncounterSummary = "尚无已结算的前线遭遇";

    public final FactionData humanFrontier = new FactionData(IDX_HUMAN, "human_frontier", "人类边境领", "§b", 10);
    public final FactionData deepforgeDwarf = new FactionData(IDX_DWARF, "deepforge_dwarf", "深炉矮人", "§6", 5);
    public final FactionData starwoodElf = new FactionData(IDX_ELF, "starwood_elf", "星林精灵", "§a", 5);
    public final FactionData ashClan = new FactionData(IDX_ASH, "ash_clan", "灰烬氏族", "§c", -20);
    public final FactionData[] factions = new FactionData[] { humanFrontier, deepforgeDwarf, starwoodElf, ashClan };

    public FrontierSandboxState() {
        initDefaultRelations();
    }

    private void initDefaultRelations() {
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                relations[i][j] = (i == j) ? 1.0f : 0.0f;
            }
        }
        setRelation(IDX_HUMAN, IDX_DWARF, 0.28f);
        setRelation(IDX_HUMAN, IDX_ELF, 0.10f);
        setRelation(IDX_HUMAN, IDX_ASH, -0.45f);
        setRelation(IDX_DWARF, IDX_ELF, -0.10f);
        setRelation(IDX_DWARF, IDX_ASH, -0.58f);
        setRelation(IDX_ELF, IDX_ASH, -0.35f);
    }

    public static FrontierSandboxState get(ServerWorld world) {
        return world.getServer().getOverworld().getPersistentStateManager()
                .getOrCreate(FrontierSandboxState::fromNbt, FrontierSandboxState::new, STATE_KEY);
    }

    public FactionData getByKey(String key) {
        if (key == null) return null;
        return switch (key.toLowerCase()) {
            case "human", "human_frontier" -> humanFrontier;
            case "dwarf", "deepforge_dwarf" -> deepforgeDwarf;
            case "elf", "starwood_elf" -> starwoodElf;
            case "ash", "ash_clan" -> ashClan;
            default -> null;
        };
    }

    public float getRelation(int a, int b) {
        if (a == b) return 1.0f;
        if (a < 0 || a >= 4 || b < 0 || b >= 4) return 0.0f;
        return relations[a][b];
    }

    public void setRelation(int a, int b, float value) {
        if (a == b || a < 0 || a >= 4 || b < 0 || b >= 4) return;
        float clamped = Math.max(-1.0f, Math.min(1.0f, value));
        relations[a][b] = clamped;
        relations[b][a] = clamped;
        if ((a == IDX_HUMAN && b == IDX_ASH) || (a == IDX_ASH && b == IDX_HUMAN)) {
            relationHumanAsh = clamped;
        }
        markDirty();
    }

    public void adjustRelation(int a, int b, float delta) {
        setRelation(a, b, getRelation(a, b) + delta);
    }

    public static String formatDiplomaticTier(float rel) {
        if (rel >= 0.55f) return "§a同盟协防";
        if (rel >= 0.20f) return "§b通商贸易";
        if (rel >= -0.15f) return "§7中立观望";
        if (rel >= -0.55f) return "§c边境摩擦";
        return "§4全面开战";
    }

    public boolean areHostile(int a, int b) {
        if (a == b) return false;
        return getRelation(a, b) < -0.15f;
    }

    public String getDominantCounterTag() {
        if (highGroundKills >= rangedKills && highGroundKills >= meleeKills && highGroundKills >= 3) return "登城";
        if (rangedKills >= meleeKills && rangedKills >= 3) return "破弓";
        if (meleeKills >= 3) return "铁壁";
        return "常规";
    }

    public String runDailyDarkForestTick() {
        return runDailyDarkForestTick(20270101L);
    }

    public String runDailyDarkForestTick(long worldSeed) {
        simDay++;
        StringBuilder news = new StringBuilder();
        FrontierLeaderManager.ensureLeadersAndTransitions(this, worldSeed, news);
        AetherConfig cfg = AetherConfig.get();
        float evoMult = (float) cfg.aiEvolutionSpeed;
        float dipMult = (float) cfg.diplomacyFrequency;

        // Task 20: Daily recency decay so T4 counter-adaptation shifts when players change tactics
        rangedKills = (int) Math.floor(rangedKills * 0.85);
        highGroundKills = (int) Math.floor(highGroundKills * 0.85);
        meleeKills = (int) Math.floor(meleeKills * 0.85);

        // 1. Anti-Snowball Coalition check
        float totalPow = 0f;
        for (FactionData f : factions) totalPow += f.compositePower();
        for (FactionData hegemon : factions) {
            float avgOthers = (totalPow - hegemon.compositePower()) / 3.0f;
            if (avgOthers > 10.0f && hegemon.compositePower() > avgOthers * 1.45f) {
                for (FactionData other : factions) {
                    if (other.index == hegemon.index) continue;
                    adjustRelation(other.index, hegemon.index, -0.22f * dipMult);
                    for (FactionData ally : factions) {
                        if (ally.index > other.index && ally.index != hegemon.index) {
                            adjustRelation(other.index, ally.index, 0.18f * dipMult);
                        }
                    }
                }
                news.append("§d⚖ 抗霸同盟触发：").append(hegemon.displayName).append(" 势大，其余三族自动靠拢戒备！ ");
                break;
            }
        }

        // 2. Passive Trade Pact dividends
        for (int i = 0; i < 4; i++) {
            for (int j = i + 1; j < 4; j++) {
                if (getRelation(i, j) >= 0.20f) {
                    factions[i].resources += 2.5f;
                    factions[j].resources += 2.5f;
                }
            }
        }

        float[][] racialTraits = {
                {1.00f, 1.00f},
                {1.15f, 1.15f},
                {0.85f, 1.25f},
                {1.25f, 0.90f}
        };

        for (FactionData me : factions) {
            FrontierLeaderManager.runDailyMandateCouncil(this, me, news);
            FactionData target = (me.currentMandate == 3 && me.mandateTarget >= 0 && me.mandateTarget < 4 && me.mandateTarget != me.index)
                    ? factions[me.mandateTarget]
                    : pickPrimaryRival(me);
            stepFaction(me, target, racialTraits[me.index][0], racialTraits[me.index][1] * evoMult, dipMult, news);
        }

        markDirty();
        return news.toString();
    }

    public FactionData pickPrimaryRival(FactionData me) {
        FactionData worst = factions[(me.index + 1) % 4];
        float lowestScore = Float.MAX_VALUE;
        for (FactionData f : factions) {
            if (f.index == me.index) continue;
            float score = getRelation(me.index, f.index) - f.exposure * 0.2f;
            if (score < lowestScore) {
                lowestScore = score;
                worst = f;
            }
        }
        return worst;
    }

    private void stepFaction(FactionData me, FactionData other, float expMult, float techMult, float dipMult, StringBuilder news) {
        float rel = getRelation(me.index, other.index);
        double[] obs = new double[] {
                Math.min(1.0, me.territory / 12.0),
                Math.min(1.0, me.army / 120.0),
                Math.min(1.0, me.resources / 120.0),
                Math.min(1.0, me.tech / 8.0),
                me.exposure,
                worldResourcesLeft / Math.max(1.0, maxWorldResources),
                other.exposure > 0.35f ? 1.0 : 0.3,
                Math.min(1.0, other.army / 120.0),
                Math.min(1.0, other.tech / 8.0),
                rel,
                rel >= 0.55f ? 1.0 : 0.0,
                Math.min(1.0, simDay / 90.0)
        };
        int act = FrontierLeaderManager.selectGuidedAction(this, me, obs);
        if (act == 5 && (me.army < 8.0f || (rel >= 0.55f && worldResourcesLeft > maxWorldResources * 0.15f))) {
            act = me.resources >= 14.0f ? 3 : 2;
        }
        me.lastAction = act;
        boolean raidWon = false;

        float upkeep = (me.army * 0.13f + me.territory * 0.28f) * (act == 0 ? 0.55f : 1.0f);
        me.resources = Math.max(0.0f, me.resources - upkeep);

        switch (act) {
            case 0:
                me.exposure = Math.max(0.05f, me.exposure - 0.12f);
                float h = Math.min(worldResourcesLeft, 3.5f);
                worldResourcesLeft -= h;
                me.resources += h;
                break;
            case 1:
                me.exposure = Math.min(1.0f, me.exposure + 0.04f);
                break;
            case 2:
                me.exposure = Math.min(1.0f, me.exposure + 0.13f);
                float c = Math.min(worldResourcesLeft, 10.0f * expMult);
                worldResourcesLeft -= c;
                me.resources += c;
                if (c > 1.0f) {
                    me.territory = Math.min(14.0f, me.territory + 0.55f * expMult);
                    me.army = Math.min(120.0f, me.army + 2.6f * expMult);
                }
                break;
            case 3:
                if (me.resources >= 12.0f) {
                    me.resources -= 12.0f;
                    me.exposure = Math.min(1.0f, me.exposure + 0.15f);
                    me.tech = Math.min(8.0f, me.tech + 0.52f * techMult);
                    news.append("§e⚡ ").append(me.displayName).append(" 突破至科技 Lv.")
                        .append(String.format("%.1f", me.tech)).append("！ ");
                }
                break;
            case 4:
                FactionData partner = (me.currentMandate == 0 && me.mandateTarget >= 0 && me.mandateTarget < 4 && me.mandateTarget != me.index)
                        ? factions[me.mandateTarget]
                        : pickBestDiplomaticPartner(me);
                adjustRelation(me.index, partner.index, 0.18f * dipMult);
                if (getRelation(me.index, partner.index) >= 0.55f) {
                    news.append("§a🤝 ").append(me.displayName).append(" 与 ").append(partner.displayName).append(" 缔结同盟协防！ ");
                }
                break;
            case 5:
                me.exposure = Math.min(1.0f, me.exposure + 0.20f);
                setRelation(me.index, other.index, Math.min(rel - 0.45f, -0.60f));
                float atk = me.compositePower();
                float def = other.compositePower() * (1.1f - other.exposure * 0.25f);
                if (atk > def) {
                    float loot = other.resources * 0.38f;
                    other.resources -= loot;
                    me.resources += loot;
                    other.army = Math.max(6.0f, other.army * 0.74f);
                    me.army = Math.max(6.0f, me.army * 0.88f);
                    raidWon = true;
                    news.append("§c⚔ ").append(me.displayName).append(" 突袭 ").append(other.displayName).append(" 掠夺补给！ ");
                } else {
                    me.army = Math.max(6.0f, me.army * 0.72f);
                }
                break;
        }
        FrontierLeaderManager.updateMandateProgress(this, me, act, raidWon, news);
    }

    private FactionData pickBestDiplomaticPartner(FactionData me) {
        FactionData best = factions[(me.index + 1) % 4];
        float bestRel = -2.0f;
        for (FactionData f : factions) {
            if (f.index == me.index) continue;
            float r = getRelation(me.index, f.index);
            if (r > bestRel) {
                bestRel = r;
                best = f;
            }
        }
        return best;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        nbt.putInt("SchemaVersion", SCHEMA_VERSION);
        nbt.putInt("SimDay", simDay);
        nbt.putFloat("WorldResourcesLeft", worldResourcesLeft);
        nbt.putFloat("RelationHA", getRelation(IDX_HUMAN, IDX_ASH));
        nbt.putLong("LastSimDay", lastSimWorldDay);
        nbt.putInt("BuiltStrongholdMask", builtStrongholdMask);
        nbt.putInt("RangedKills", rangedKills);
        nbt.putInt("HighGroundKills", highGroundKills);
        nbt.putInt("MeleeKills", meleeKills);
        nbt.put("Human", humanFrontier.toNbt());
        nbt.put("Dwarf", deepforgeDwarf.toNbt());
        nbt.put("Elf", starwoodElf.toNbt());
        nbt.put("Ash", ashClan.toNbt());

        NbtCompound relNbt = new NbtCompound();
        for (int i = 0; i < 4; i++) {
            for (int j = i + 1; j < 4; j++) {
                relNbt.putFloat("r_" + i + "_" + j, relations[i][j]);
            }
        }
        nbt.put("RelMatrix", relNbt);

        NbtCompound enc = new NbtCompound();
        enc.putInt("Id", encounterId);
        enc.putInt("Phase", encounterPhase);
        enc.putInt("SupplyChoice", encounterSupplyChoice);
        enc.putString("SupplierName", encounterSupplierName);
        enc.putInt("CaptureProgress", encounterCaptureProgress);
        enc.putInt("ElapsedSeconds", encounterElapsedSeconds);
        enc.putInt("Winner", encounterWinner);
        enc.putBoolean("RewardApplied", encounterRewardApplied);
        enc.putString("LastSummary", lastEncounterSummary);
        nbt.put("FrontlineEncounter", enc);
        return nbt;
    }

    public static FrontierSandboxState fromNbt(NbtCompound nbt) {
        FrontierSandboxState st = new FrontierSandboxState();
        if (nbt.contains("SimDay", NbtElement.INT_TYPE)) st.simDay = nbt.getInt("SimDay");
        if (nbt.contains("WorldResourcesLeft", NbtElement.FLOAT_TYPE)) st.worldResourcesLeft = nbt.getFloat("WorldResourcesLeft");
        if (nbt.contains("RelationHA", NbtElement.FLOAT_TYPE)) st.setRelation(IDX_HUMAN, IDX_ASH, nbt.getFloat("RelationHA"));
        if (nbt.contains("LastSimDay", NbtElement.LONG_TYPE)) st.lastSimWorldDay = nbt.getLong("LastSimDay");
        if (nbt.contains("BuiltStrongholdMask", NbtElement.INT_TYPE)) st.builtStrongholdMask = nbt.getInt("BuiltStrongholdMask");
        if (nbt.contains("RangedKills", NbtElement.INT_TYPE)) st.rangedKills = nbt.getInt("RangedKills");
        if (nbt.contains("HighGroundKills", NbtElement.INT_TYPE)) st.highGroundKills = nbt.getInt("HighGroundKills");
        if (nbt.contains("MeleeKills", NbtElement.INT_TYPE)) st.meleeKills = nbt.getInt("MeleeKills");
        if (nbt.contains("Human", NbtElement.COMPOUND_TYPE)) st.humanFrontier.fromNbt(nbt.getCompound("Human"));
        if (nbt.contains("Dwarf", NbtElement.COMPOUND_TYPE)) st.deepforgeDwarf.fromNbt(nbt.getCompound("Dwarf"));
        if (nbt.contains("Elf", NbtElement.COMPOUND_TYPE)) st.starwoodElf.fromNbt(nbt.getCompound("Elf"));
        if (nbt.contains("Ash", NbtElement.COMPOUND_TYPE)) st.ashClan.fromNbt(nbt.getCompound("Ash"));
        if (nbt.contains("RelMatrix", NbtElement.COMPOUND_TYPE)) {
            NbtCompound relNbt = nbt.getCompound("RelMatrix");
            for (int i = 0; i < 4; i++) {
                for (int j = i + 1; j < 4; j++) {
                    String k = "r_" + i + "_" + j;
                    if (relNbt.contains(k, NbtElement.FLOAT_TYPE)) {
                        st.setRelation(i, j, relNbt.getFloat(k));
                    }
                }
            }
        }
        if (nbt.contains("FrontlineEncounter", NbtElement.COMPOUND_TYPE)) {
            NbtCompound enc = nbt.getCompound("FrontlineEncounter");
            if (enc.contains("Id", NbtElement.INT_TYPE)) st.encounterId = enc.getInt("Id");
            if (enc.contains("Phase", NbtElement.INT_TYPE)) st.encounterPhase = enc.getInt("Phase");
            if (enc.contains("SupplyChoice", NbtElement.INT_TYPE)) st.encounterSupplyChoice = enc.getInt("SupplyChoice");
            if (enc.contains("SupplierName", NbtElement.STRING_TYPE)) st.encounterSupplierName = enc.getString("SupplierName");
            if (enc.contains("CaptureProgress", NbtElement.INT_TYPE)) st.encounterCaptureProgress = enc.getInt("CaptureProgress");
            if (enc.contains("ElapsedSeconds", NbtElement.INT_TYPE)) st.encounterElapsedSeconds = enc.getInt("ElapsedSeconds");
            if (enc.contains("Winner", NbtElement.INT_TYPE)) st.encounterWinner = enc.getInt("Winner");
            if (enc.contains("RewardApplied", NbtElement.BYTE_TYPE)) st.encounterRewardApplied = enc.getBoolean("RewardApplied");
            if (enc.contains("LastSummary", NbtElement.STRING_TYPE)) st.lastEncounterSummary = enc.getString("LastSummary");
        }
        return st;
    }
}
