package com.aetherash.relic;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class DarkForestBrain {
    public static final String[] ACTION_NAMES = {
            "静默藏城", "隐蔽斥候", "扩张采矿", "技术爆炸", "外交结盟", "先发打击"
    };

    private static final int IN_DIM = 12;
    private static final int HID_DIM = 16;
    private static final int OUT_DIM = 6;

    private static double[][] w1 = new double[HID_DIM][IN_DIM];
    private static double[] b1 = new double[HID_DIM];
    private static double[][] w2 = new double[OUT_DIM][HID_DIM];
    private static double[] b2 = new double[OUT_DIM];
    private static boolean loaded = false;

    public static void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        try (InputStream is = DarkForestBrain.class.getResourceAsStream("/data/relic_ruin/ai/dark_forest_policy.json")) {
            if (is == null) return;
            JsonObject root = JsonParser.parseReader(new InputStreamReader(is, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray jw1 = root.getAsJsonArray("w1");
            JsonArray jb1 = root.getAsJsonArray("b1");
            JsonArray jw2 = root.getAsJsonArray("w2");
            JsonArray jb2 = root.getAsJsonArray("b2");
            for (int i = 0; i < HID_DIM; i++) {
                b1[i] = jb1.get(i).getAsDouble();
                JsonArray row = jw1.get(i).getAsJsonArray();
                for (int j = 0; j < IN_DIM; j++) w1[i][j] = row.get(j).getAsDouble();
            }
            for (int k = 0; k < OUT_DIM; k++) {
                b2[k] = jb2.get(k).getAsDouble();
                JsonArray row = jw2.get(k).getAsJsonArray();
                for (int i = 0; i < HID_DIM; i++) w2[k][i] = row.get(i).getAsDouble();
            }
        } catch (Exception e) {
            RelicRuinMod.LOGGER.warn("[DarkForestBrain] Fallback heuristic active: {}", e.getMessage());
        }
    }

    public static int predict(double[] obs) {
        ensureLoaded();
        double[] h = new double[HID_DIM];
        for (int i = 0; i < HID_DIM; i++) {
            double s = b1[i];
            for (int j = 0; j < IN_DIM && j < obs.length; j++) s += w1[i][j] * obs[j];
            h[i] = Math.tanh(s);
        }
        int best = 0;
        double bestVal = -1e9;
        for (int k = 0; k < OUT_DIM; k++) {
            double s = b2[k];
            for (int i = 0; i < HID_DIM; i++) s += w2[k][i] * h[i];
            if (s > bestVal) {
                bestVal = s;
                best = k;
            }
        }
        return best;
    }
}
