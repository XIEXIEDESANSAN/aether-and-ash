package com.aetherash.relic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

public class DarkForestBrain {
    public static final String[] ACTION_NAMES = {
            "静默藏城", "隐蔽斥候", "扩张采矿", "技术爆炸", "外交结盟", "先发打击"
    };

    public static final String[] EXPECTED_ACTION_KEYS = {
            "HIDE_SILENCE", "SCOUT_RECON", "EXPAND_MINE",
            "TECH_EXPLOSION", "DIPLOMACY_ALLY", "PREEMPTIVE_STRIKE"
    };

    public static final int IN_DIM = 12;
    public static final int HID_DIM = 16;
    public static final int OUT_DIM = 6;

    private static double[][] w1 = null;
    private static double[] b1 = null;
    private static double[][] w2 = null;
    private static double[] b2 = null;
    private static boolean loadAttempted = false;
    private static boolean modelValid = false;
    private static String lastError = "未加载";

    public static boolean isModelValid() {
        ensureLoaded();
        return modelValid;
    }

    public static String getLastError() {
        return lastError;
    }

    public static synchronized void ensureLoaded() {
        if (loadAttempted) return;
        loadAttempted = true;
        try (InputStream is = DarkForestBrain.class.getResourceAsStream("/data/relic_ruin/ai/dark_forest_policy.json")) {
            if (is == null) {
                rejectModel("内置策略文件 /data/relic_ruin/ai/dark_forest_policy.json 缺失");
                return;
            }
            loadFromReader(new InputStreamReader(is, StandardCharsets.UTF_8), "classpath:dark_forest_policy.json");
        } catch (Exception e) {
            rejectModel("读取策略文件异常: " + e.getMessage());
        }
    }

    /**
     * Strictly validates JSON policy into temporary arrays before activating.
     * Never leaves half-loaded or all-zero weights active on failure.
     */
    public static synchronized boolean loadFromReader(Reader reader, String sourceLabel) {
        loadAttempted = true;
        try {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (parsed == null || !parsed.isJsonObject()) {
                rejectModel(sourceLabel + ": 根节点不是 JSON 对象");
                return false;
            }
            JsonObject root = parsed.getAsJsonObject();

            // 1. Validate canonical action ordering
            if (!root.has("actions") || !root.get("actions").isJsonArray()) {
                rejectModel(sourceLabel + ": 缺少 actions 数组");
                return false;
            }
            JsonArray jActions = root.getAsJsonArray("actions");
            if (jActions.size() != OUT_DIM) {
                rejectModel(sourceLabel + ": actions 长度=" + jActions.size() + " (预期 " + OUT_DIM + ")");
                return false;
            }
            for (int k = 0; k < OUT_DIM; k++) {
                String key = jActions.get(k).getAsString();
                if (!EXPECTED_ACTION_KEYS[k].equals(key)) {
                    rejectModel(sourceLabel + ": actions[" + k + "]=" + key + " 与预期 " + EXPECTED_ACTION_KEYS[k] + " 不符");
                    return false;
                }
            }

            // 2. Validate dimensions & finiteness into temporary buffers
            double[][] candW1 = parseMatrix(root, "w1", HID_DIM, IN_DIM, sourceLabel);
            double[] candB1 = parseVector(root, "b1", HID_DIM, sourceLabel);
            double[][] candW2 = parseMatrix(root, "w2", OUT_DIM, HID_DIM, sourceLabel);
            double[] candB2 = parseVector(root, "b2", OUT_DIM, sourceLabel);

            // 3. Atomic commit only after full validation passes
            w1 = candW1;
            b1 = candB1;
            w2 = candW2;
            b2 = candB2;
            modelValid = true;
            lastError = "";
            return true;
        } catch (Exception e) {
            rejectModel(sourceLabel + ": " + e.getMessage());
            return false;
        }
    }

    private static double[][] parseMatrix(JsonObject root, String key, int rows, int cols, String src) {
        if (!root.has(key) || !root.get(key).isJsonArray()) {
            throw new IllegalArgumentException("缺少矩阵 " + key);
        }
        JsonArray arr = root.getAsJsonArray(key);
        if (arr.size() != rows) {
            throw new IllegalArgumentException(key + " 行数=" + arr.size() + " (预期 " + rows + ")");
        }
        double[][] out = new double[rows][cols];
        for (int r = 0; r < rows; r++) {
            if (!arr.get(r).isJsonArray()) {
                throw new IllegalArgumentException(key + "[" + r + "] 不是数组");
            }
            JsonArray row = arr.get(r).getAsJsonArray();
            if (row.size() != cols) {
                throw new IllegalArgumentException(key + "[" + r + "] 列数=" + row.size() + " (预期 " + cols + ")");
            }
            for (int c = 0; c < cols; c++) {
                double v = row.get(c).getAsDouble();
                if (!Double.isFinite(v)) {
                    throw new IllegalArgumentException(key + "[" + r + "][" + c + "] 为非有限值(" + v + ")");
                }
                out[r][c] = v;
            }
        }
        return out;
    }

    private static double[] parseVector(JsonObject root, String key, int len, String src) {
        if (!root.has(key) || !root.get(key).isJsonArray()) {
            throw new IllegalArgumentException("缺少向量 " + key);
        }
        JsonArray arr = root.getAsJsonArray(key);
        if (arr.size() != len) {
            throw new IllegalArgumentException(key + " 长度=" + arr.size() + " (预期 " + len + ")");
        }
        double[] out = new double[len];
        for (int i = 0; i < len; i++) {
            double v = arr.get(i).getAsDouble();
            if (!Double.isFinite(v)) {
                throw new IllegalArgumentException(key + "[" + i + "] 为非有限值(" + v + ")");
            }
            out[i] = v;
        }
        return out;
    }

    private static void rejectModel(String reason) {
        w1 = null;
        b1 = null;
        w2 = null;
        b2 = null;
        modelValid = false;
        lastError = reason;
        RelicRuinMod.LOGGER.warn("[DarkForestBrain] 模型校验未通过，已切换至可解释规则保底决策: {}", reason);
    }

    public static class ParsedModel {
        public final double[][] w1;
        public final double[] b1;
        public final double[][] w2;
        public final double[] b2;
        public final String sha256;

        public ParsedModel(double[][] w1, double[] b1, double[][] w2, double[] b2, String sha256) {
            this.w1 = w1;
            this.b1 = b1;
            this.w2 = w2;
            this.b2 = b2;
            this.sha256 = sha256;
        }

        public double[] logits(double[] obs) {
            if (obs == null || obs.length < IN_DIM) return null;
            for (int j = 0; j < IN_DIM; j++) {
                if (!Double.isFinite(obs[j])) return null;
            }
            double[] h = new double[HID_DIM];
            for (int i = 0; i < HID_DIM; i++) {
                double s = b1[i];
                for (int j = 0; j < IN_DIM; j++) s += w1[i][j] * obs[j];
                h[i] = Math.tanh(s);
            }
            double[] out = new double[OUT_DIM];
            for (int k = 0; k < OUT_DIM; k++) {
                double s = b2[k];
                for (int i = 0; i < HID_DIM; i++) s += w2[k][i] * h[i];
                out[k] = Double.isFinite(s) ? s : 0.0;
            }
            return out;
        }
    }

    /**
     * Parses and validates an external 12->16->6 ActionMLP JSON without mutating the global default model.
     * Used by FrontierLeaderManager to load cloud-trained per-profile leader weights from portable_pack.
     */
    public static ParsedModel parseAndValidateExternal(Reader reader, String sourceLabel, String sha256) {
        JsonElement parsed = JsonParser.parseReader(reader);
        if (parsed == null || !parsed.isJsonObject()) {
            throw new IllegalArgumentException(sourceLabel + ": 根节点不是 JSON 对象");
        }
        JsonObject root = parsed.getAsJsonObject();
        if (!root.has("actions") || !root.get("actions").isJsonArray()) {
            throw new IllegalArgumentException(sourceLabel + ": 缺少 actions 数组");
        }
        JsonArray jActions = root.getAsJsonArray("actions");
        if (jActions.size() != OUT_DIM) {
            throw new IllegalArgumentException(sourceLabel + ": actions 长度=" + jActions.size());
        }
        for (int k = 0; k < OUT_DIM; k++) {
            String key = jActions.get(k).getAsString();
            if (!EXPECTED_ACTION_KEYS[k].equals(key)) {
                throw new IllegalArgumentException(sourceLabel + ": actions[" + k + "]=" + key + " 与预期不符");
            }
        }
        double[][] cw1 = parseMatrix(root, "w1", HID_DIM, IN_DIM, sourceLabel);
        double[] cb1 = parseVector(root, "b1", HID_DIM, sourceLabel);
        double[][] cw2 = parseMatrix(root, "w2", OUT_DIM, HID_DIM, sourceLabel);
        double[] cb2 = parseVector(root, "b2", OUT_DIM, sourceLabel);
        return new ParsedModel(cw1, cb1, cw2, cb2, sha256);
    }

    public static double[] predictLogits(double[] obs) {
        ensureLoaded();
        if (!modelValid || obs == null || obs.length < IN_DIM) {
            return null;
        }
        for (int j = 0; j < IN_DIM; j++) {
            if (!Double.isFinite(obs[j])) {
                return null;
            }
        }
        double[] h = new double[HID_DIM];
        for (int i = 0; i < HID_DIM; i++) {
            double s = b1[i];
            for (int j = 0; j < IN_DIM; j++) s += w1[i][j] * obs[j];
            h[i] = Math.tanh(s);
        }
        double[] out = new double[OUT_DIM];
        for (int k = 0; k < OUT_DIM; k++) {
            double s = b2[k];
            for (int i = 0; i < HID_DIM; i++) s += w2[k][i] * h[i];
            out[k] = Double.isFinite(s) ? s : 0.0;
        }
        return out;
    }

    public static int predict(double[] obs) {
        double[] logits = predictLogits(obs);
        if (logits == null) {
            return predictFallback(obs);
        }
        int best = 0;
        double bestVal = logits[0];
        for (int k = 1; k < OUT_DIM; k++) {
            if (logits[k] > bestVal) {
                bestVal = logits[k];
                best = k;
            }
        }
        return best;
    }

    /**
     * Interpretable rule-based fallback used only when model loading/validation fails
     * or an observation vector is malformed.
     */
    public static int predictFallback(double[] obs) {
        if (obs == null || obs.length < IN_DIM) return 0; // HIDE_SILENCE
        double army = safe(obs[1]);
        double res = safe(obs[2]);
        double tech = safe(obs[3]);
        double exposure = safe(obs[4]);
        double worldRes = safe(obs[5]);
        double vis = safe(obs[6]);
        double enemyArmy = safe(obs[7]);
        double enemyTech = safe(obs[8]);
        double rel = safe(obs[9]);

        if (exposure > 0.72 && army < 0.25) return 0; // High exposure & weak -> HIDE
        if (res < 0.12 && worldRes > 0.08) return 2;  // Low resources -> EXPAND_MINE
        if (army > 0.15 && rel < -0.15 && army > enemyArmy * 1.25 + 0.08) return 5; // Clear edge -> STRIKE
        if (res >= 0.15 && tech < enemyTech + 0.05) return 3; // Catch up tech -> TECH_EXPLOSION
        if (enemyArmy > army * 1.20 && rel > -0.50) return 4; // Outnumbered -> DIPLOMACY_ALLY
        if (vis < 0.35) return 1; // Fog of war -> SCOUT_RECON
        return worldRes > 0.05 ? 2 : 0;
    }

    private static double safe(double v) {
        return Double.isFinite(v) ? v : 0.0;
    }
}
