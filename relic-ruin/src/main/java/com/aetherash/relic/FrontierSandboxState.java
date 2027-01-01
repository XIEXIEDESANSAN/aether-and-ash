package com.aetherash.relic;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.PersistentState;

public class FrontierSandboxState extends PersistentState {
    public static final int SCHEMA_VERSION = 1;
    public static final String STATE_KEY = "relic_frontier_sandbox";

    public static class FactionData {
        public String id;
        public String displayName;
        public float territory = 2.5f;
        public float army = 20.0f;
        public float resources = 35.0f;
        public float tech = 1.0f;
        public float exposure = 0.20f;
        public int lastAction = 0;
        public int playerReputation = 0;

        public FactionData(String id, String displayName, int initRep) {
            this.id = id;
            this.displayName = displayName;
            this.playerReputation = initRep;
        }

        public int getEvolutionTier() {
            if (tech >= 4.5f) return 4;
            if (tech >= 3.0f) return 3;
            if (tech >= 1.8f) return 2;
            return 1;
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
        }
    }

    public int simDay = 0;
    public float maxWorldResources = 320.0f;
    public float worldResourcesLeft = 320.0f;
    public float relationHumanAsh = -0.35f; // -1..+1
    public long lastSimWorldDay = -1L;

    // Player combat-habit telemetry for T4 Adaptive Commanders
    public int rangedKills = 0;
    public int highGroundKills = 0;
    public int meleeKills = 0;

    public final FactionData humanFrontier = new FactionData("human_frontier", "人类边境领", 10);
    public final FactionData ashClan = new FactionData("ash_clan", "灰烬氏族", -20);

    public static FrontierSandboxState get(ServerWorld world) {
        return world.getServer().getOverworld().getPersistentStateManager()
                .getOrCreate(FrontierSandboxState::fromNbt, FrontierSandboxState::new, STATE_KEY);
    }

    public String getDominantCounterTag() {
        if (highGroundKills >= rangedKills && highGroundKills >= meleeKills && highGroundKills >= 3) return "登城";
        if (rangedKills >= meleeKills && rangedKills >= 3) return "破弓";
        if (meleeKills >= 3) return "铁壁";
        return "常规";
    }

    public String runDailyDarkForestTick() {
        simDay++;
        StringBuilder news = new StringBuilder();
        stepFaction(humanFrontier, ashClan, 1.0f, 1.0f, news);
        stepFaction(ashClan, humanFrontier, 1.2f, 0.9f, news);
        markDirty();
        return news.toString();
    }

    private void stepFaction(FactionData me, FactionData other, float expMult, float techMult, StringBuilder news) {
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
                relationHumanAsh,
                relationHumanAsh > 0.45f ? 1.0 : 0.0,
                Math.min(1.0, simDay / 90.0)
        };
        int act = DarkForestBrain.predict(obs);
        me.lastAction = act;

        float upkeep = (me.army * 0.14f + me.territory * 0.3f) * (act == 0 ? 0.55f : 1.0f);
        me.resources = Math.max(0.0f, me.resources - upkeep);

        switch (act) {
            case 0: // HIDE
                me.exposure = Math.max(0.05f, me.exposure - 0.12f);
                float h = Math.min(worldResourcesLeft, 3.0f);
                worldResourcesLeft -= h;
                me.resources += h;
                break;
            case 1: // SCOUT
                me.exposure = Math.min(1.0f, me.exposure + 0.04f);
                break;
            case 2: // EXPAND
                me.exposure = Math.min(1.0f, me.exposure + 0.14f);
                float c = Math.min(worldResourcesLeft, 10.0f * expMult);
                worldResourcesLeft -= c;
                me.resources += c;
                if (c > 1.0f) {
                    me.territory = Math.min(14.0f, me.territory + 0.55f * expMult);
                    me.army = Math.min(120.0f, me.army + 2.5f * expMult);
                }
                break;
            case 3: // TECH
                if (me.resources >= 12.0f) {
                    me.resources -= 12.0f;
                    me.exposure = Math.min(1.0f, me.exposure + 0.16f);
                    me.tech = Math.min(8.0f, me.tech + 0.55f * techMult);
                    news.append("§e⚡ ").append(me.displayName).append(" 完成魔导/锻造突破(Lv.")
                        .append(String.format("%.1f", me.tech)).append(")！ ");
                }
                break;
            case 4: // DIPLOMACY
                relationHumanAsh = Math.min(1.0f, relationHumanAsh + 0.15f);
                if (relationHumanAsh > 0.45f) {
                    me.resources += 4.0f;
                    other.resources += 4.0f;
                }
                break;
            case 5: // STRIKE
                me.exposure = Math.min(1.0f, me.exposure + 0.20f);
                relationHumanAsh = -1.0f;
                float atk = me.army * (1.0f + me.tech * 0.4f);
                float def = other.army * (1.0f + other.tech * 0.4f) * (1.1f - other.exposure * 0.25f);
                if (atk > def) {
                    float loot = other.resources * 0.4f;
                    other.resources -= loot;
                    me.resources += loot;
                    other.army = Math.max(6.0f, other.army * 0.72f);
                    me.army = Math.max(6.0f, me.army * 0.86f);
                    news.append("§c⚔ ").append(me.displayName).append(" 突袭 ").append(other.displayName).append(" 并掠夺补给！ ");
                } else {
                    me.army = Math.max(6.0f, me.army * 0.70f);
                }
                break;
        }
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        nbt.putInt("SchemaVersion", SCHEMA_VERSION);
        nbt.putInt("SimDay", simDay);
        nbt.putFloat("WorldResourcesLeft", worldResourcesLeft);
        nbt.putFloat("RelationHA", relationHumanAsh);
        nbt.putLong("LastSimDay", lastSimWorldDay);
        nbt.putInt("RangedKills", rangedKills);
        nbt.putInt("HighGroundKills", highGroundKills);
        nbt.putInt("MeleeKills", meleeKills);
        nbt.put("Human", humanFrontier.toNbt());
        nbt.put("Ash", ashClan.toNbt());
        return nbt;
    }

    public static FrontierSandboxState fromNbt(NbtCompound nbt) {
        FrontierSandboxState st = new FrontierSandboxState();
        if (nbt.contains("SimDay", NbtElement.INT_TYPE)) st.simDay = nbt.getInt("SimDay");
        if (nbt.contains("WorldResourcesLeft", NbtElement.FLOAT_TYPE)) st.worldResourcesLeft = nbt.getFloat("WorldResourcesLeft");
        if (nbt.contains("RelationHA", NbtElement.FLOAT_TYPE)) st.relationHumanAsh = nbt.getFloat("RelationHA");
        if (nbt.contains("LastSimDay", NbtElement.LONG_TYPE)) st.lastSimWorldDay = nbt.getLong("LastSimDay");
        if (nbt.contains("RangedKills", NbtElement.INT_TYPE)) st.rangedKills = nbt.getInt("RangedKills");
        if (nbt.contains("HighGroundKills", NbtElement.INT_TYPE)) st.highGroundKills = nbt.getInt("HighGroundKills");
        if (nbt.contains("MeleeKills", NbtElement.INT_TYPE)) st.meleeKills = nbt.getInt("MeleeKills");
        if (nbt.contains("Human", NbtElement.COMPOUND_TYPE)) st.humanFrontier.fromNbt(nbt.getCompound("Human"));
        if (nbt.contains("Ash", NbtElement.COMPOUND_TYPE)) st.ashClan.fromNbt(nbt.getCompound("Ash"));
        return st;
    }
}
