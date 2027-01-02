package com.aetherash.relic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;

/**
 * Task 50: Dedicated loader & inference engine for mandate_residual_v1 (24 -> 12(tanh) -> 1).
 * Strictly isolated from DarkForestBrain (12 -> 16 -> 6).
 * Validates model_kind, architecture, feature/profile/mandate ordering, rule_hash,
 * leaders_fingerprint, and finite weights atomically; falls back cleanly to rule scoring on any mismatch.
 */
public class MandateBrain {
    public static final int IN_DIM = 24;
    public static final int HID_DIM = 12;
    public static final double DEFAULT_MAX_BONUS = 20.0;

    public static final String[] EXPECTED_PROFILES = {
            "balanced", "diplomat", "pioneer", "scholar", "hawk", "warden"
    };
    public static final String[] EXPECTED_MANDATES = {
            "trade", "expand", "research", "retaliate", "recover"
    };
    public static final String[] EXPECTED_FEATURES = {
            "balanced", "diplomat", "pioneer", "scholar", "hawk", "warden",
            "trade", "expand", "research", "retaliate", "recover",
            "need", "feasibility", "preference", "progress", "is_current",
            "days_in_policy", "days_remaining", "supply_days", "army_loss",
            "world_stock", "relative_strength", "tech_gap", "trade_share"
    };

    private static double[][] w1 = null;
    private static double[] b1 = null;
    private static double[] w2 = null;
    private static double b2 = 0.0;
    private static double maxBonus = DEFAULT_MAX_BONUS;
    private static boolean modelValid = false;
    private static String activeRuleHash = "";
    private static String activeLeadersFingerprint = "";
    private static String lastError = "未加载（默认规则模式）";

    public static boolean isModelValid() {
        return modelValid;
    }

    public static String getLastError() {
        return lastError;
    }

    public static String getActiveRuleHash() {
        return activeRuleHash;
    }

    public static String getActiveLeadersFingerprint() {
        return activeLeadersFingerprint;
    }

    /**
     * Atomically loads and validates a mandate_residual_v1 JSON model.
     * Pass expectedRuleHash / expectedLeadersFingerprint (or empty string to skip optional external check).
     */
    public static synchronized boolean loadFromReader(
            Reader reader,
            String sourceLabel,
            String expectedRuleHash,
            String expectedLeadersFingerprint
    ) {
        try {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (parsed == null || !parsed.isJsonObject()) {
                return reject(sourceLabel + ": 根节点不是 JSON 对象");
            }
            JsonObject root = parsed.getAsJsonObject();

            String kind = root.has("model_kind") ? root.get("model_kind").getAsString() : "";
            if (!"mandate_residual_v1".equals(kind)) {
                return reject(sourceLabel + ": model_kind=" + kind + " (预期 mandate_residual_v1)");
            }

            if (!root.has("architecture") || !root.get("architecture").isJsonArray()) {
                return reject(sourceLabel + ": 缺少 architecture 数组");
            }
            JsonArray arch = root.getAsJsonArray("architecture");
            if (arch.size() != 3 || arch.get(0).getAsInt() != IN_DIM || arch.get(1).getAsInt() != HID_DIM || arch.get(2).getAsInt() != 1) {
                return reject(sourceLabel + ": architecture 不匹配 [24, 12, 1]");
            }

            validateStringArray(root, "profiles", EXPECTED_PROFILES, sourceLabel);
            validateStringArray(root, "mandates", EXPECTED_MANDATES, sourceLabel);
            validateStringArray(root, "features", EXPECTED_FEATURES, sourceLabel);

            String ruleHash = root.has("rule_hash") ? root.get("rule_hash").getAsString() : "";
            String leadersFp = root.has("leaders_fingerprint") ? root.get("leaders_fingerprint").getAsString() : "";
            if (expectedRuleHash != null && !expectedRuleHash.isEmpty() && !expectedRuleHash.equals(ruleHash)) {
                return reject(sourceLabel + ": rule_hash 不匹配 (" + ruleHash + " != " + expectedRuleHash + ")");
            }
            if (expectedLeadersFingerprint != null && !expectedLeadersFingerprint.isEmpty() && !expectedLeadersFingerprint.equals(leadersFp)) {
                return reject(sourceLabel + ": 六领袖指纹不匹配 (" + leadersFp + " != " + expectedLeadersFingerprint + ")");
            }

            double[][] candW1 = parseMatrix(root, "w1", HID_DIM, IN_DIM);
            double[] candB1 = parseVector(root, "b1", HID_DIM);
            double[] candW2 = parseVector(root, "w2", HID_DIM);
            if (!root.has("b2") || !root.get("b2").isJsonPrimitive()) {
                throw new IllegalArgumentException("缺少标量 b2");
            }
            double candB2 = root.get("b2").getAsDouble();
            if (!Double.isFinite(candB2)) {
                throw new IllegalArgumentException("b2 为非有限值");
            }
            double candMaxBonus = root.has("max_bonus") ? root.get("max_bonus").getAsDouble() : DEFAULT_MAX_BONUS;
            if (!Double.isFinite(candMaxBonus) || candMaxBonus <= 0.0) {
                candMaxBonus = DEFAULT_MAX_BONUS;
            }

            // Atomic activation
            w1 = candW1;
            b1 = candB1;
            w2 = candW2;
            b2 = candB2;
            maxBonus = candMaxBonus;
            activeRuleHash = ruleHash;
            activeLeadersFingerprint = leadersFp;
            modelValid = true;
            lastError = "";
            return true;
        } catch (Exception e) {
            return reject(sourceLabel + ": " + e.getMessage());
        }
    }

    public static synchronized void resetToRuleBaseline(String reason) {
        reject(reason);
    }

    private static boolean reject(String reason) {
        w1 = null;
        b1 = null;
        w2 = null;
        b2 = 0.0;
        modelValid = false;
        activeRuleHash = "";
        activeLeadersFingerprint = "";
        lastError = reason;
        RelicRuinMod.LOGGER.warn("[MandateBrain] 国策学习模型未激活，已回退至确定性规则评分: {}", reason);
        return false;
    }

    /**
     * Unified 24-dim feature builder matching Python frontier_java_v1.evaluate_mandate_candidates().
     */
    public static double[] buildMandateFeatures(
            int profileIdx,
            int mandateIdx,
            double need,
            double feasibility,
            double preference,
            double progress,
            boolean isCurrent,
            int daysInPolicy,
            int daysRemaining,
            double supplyDaysNorm,
            double armyLossRatio,
            double worldStockRatio,
            double relativeStrength,
            double techGapNorm,
            double tradeShare
    ) {
        double[] f = new double[IN_DIM];
        if (profileIdx >= 0 && profileIdx < 6) f[profileIdx] = 1.0;
        if (mandateIdx >= 0 && mandateIdx < 5) f[6 + mandateIdx] = 1.0;
        f[11] = clip01(need);
        f[12] = clip01(feasibility);
        f[13] = clip01(preference);
        f[14] = clip01(progress);
        f[15] = isCurrent ? 1.0 : 0.0;
        f[16] = clip01(daysInPolicy / 12.0);
        f[17] = clip01(Math.max(1, daysRemaining) / 12.0);
        f[18] = clip01(supplyDaysNorm);
        f[19] = clip01(armyLossRatio);
        f[20] = clip01(worldStockRatio);
        f[21] = clip01(relativeStrength);
        f[22] = clip01(techGapNorm);
        f[23] = clip01(tradeShare);
        return f;
    }

    public static double ruleScore(double[] feats) {
        if (feats == null || feats.length < IN_DIM) return 0.0;
        return 40.0 * clip01(feats[11])
                + 30.0 * clip01(feats[12])
                + 20.0 * clip01(feats[13])
                + 10.0 * clip01(feats[14]);
    }

    /**
     * Computes residual bonus = maxBonus * tanh(raw_linear). Returns 0.0 when model is inactive/invalid.
     */
    public static double residualBonus(double[] feats) {
        if (!modelValid || feats == null || feats.length < IN_DIM) {
            return 0.0;
        }
        for (int j = 0; j < IN_DIM; j++) {
            if (!Double.isFinite(feats[j])) return 0.0;
        }
        double[] h = new double[HID_DIM];
        for (int i = 0; i < HID_DIM; i++) {
            double s = b1[i];
            for (int j = 0; j < IN_DIM; j++) s += w1[i][j] * feats[j];
            h[i] = Math.tanh(s);
        }
        double raw = b2;
        for (int i = 0; i < HID_DIM; i++) raw += w2[i] * h[i];
        return Double.isFinite(raw) ? maxBonus * Math.tanh(raw) : 0.0;
    }

    public static double scoreCandidate(double[] feats) {
        return ruleScore(feats) + residualBonus(feats);
    }

    private static double clip01(double v) {
        if (!Double.isFinite(v) || v < 0.0) return 0.0;
        return Math.min(1.0, v);
    }

    private static void validateStringArray(JsonObject root, String key, String[] expected, String src) {
        if (!root.has(key) || !root.get(key).isJsonArray()) {
            throw new IllegalArgumentException("缺少数组 " + key);
        }
        JsonArray arr = root.getAsJsonArray(key);
        if (arr.size() != expected.length) {
            throw new IllegalArgumentException(key + " 长度=" + arr.size() + " (预期 " + expected.length + ")");
        }
        for (int i = 0; i < expected.length; i++) {
            String got = arr.get(i).getAsString();
            if (!expected[i].equals(got)) {
                throw new IllegalArgumentException(key + "[" + i + "]=" + got + " (预期 " + expected[i] + ")");
            }
        }
    }

    private static double[][] parseMatrix(JsonObject root, String key, int rows, int cols) {
        if (!root.has(key) || !root.get(key).isJsonArray()) {
            throw new IllegalArgumentException("缺少矩阵 " + key);
        }
        JsonArray arr = root.getAsJsonArray(key);
        if (arr.size() != rows) {
            throw new IllegalArgumentException(key + " 行数=" + arr.size() + " (预期 " + rows + ")");
        }
        double[][] out = new double[rows][cols];
        for (int r = 0; r < rows; r++) {
            JsonArray row = arr.get(r).getAsJsonArray();
            if (row.size() != cols) {
                throw new IllegalArgumentException(key + "[" + r + "] 列数=" + row.size() + " (预期 " + cols + ")");
            }
            for (int c = 0; c < cols; c++) {
                double v = row.get(c).getAsDouble();
                if (!Double.isFinite(v)) throw new IllegalArgumentException(key + "[" + r + "][" + c + "] 非有限值");
                out[r][c] = v;
            }
        }
        return out;
    }

    private static double[] parseVector(JsonObject root, String key, int len) {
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
            if (!Double.isFinite(v)) throw new IllegalArgumentException(key + "[" + i + "] 非有限值");
            out[i] = v;
        }
        return out;
    }
}
