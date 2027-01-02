package com.aetherash.relic;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Zero-dependency Java-vs-Python numeric parity verifier (Tasks 14 & 50).
 * Validates that Java DarkForestBrain and MandateBrain match Python frontier_java_v1
 * to < 1e-6 across all 8 alignment scenarios (builtin ActionMLP, MC ActionMLP,
 * 24-dim feature builder, rule score, residual bonus, and total mandate score).
 */
public class JavaPythonParityTest {
    private static final double TOL = 1e-6;

    public static void main(String[] args) throws Exception {
        Path root = args.length > 0 ? Path.of(args[0]) : Path.of("..").toAbsolutePath().normalize();
        Path fixturesPath = root.resolve("docs/parity_fixtures_8cases.json");
        Path mandatePath = root.resolve("docs/parity_test_mandate.json");
        Path builtinPath = root.resolve("relic-ruin/src/main/resources/data/relic_ruin/ai/dark_forest_policy.json");
        Path mcPath = root.resolve("dark_forest_policy_mc.json");

        JsonObject rootObj = JsonParser.parseString(Files.readString(fixturesPath, StandardCharsets.UTF_8)).getAsJsonObject();
        String ruleHash = rootObj.get("rule_hash").getAsString();
        String leadersFp = rootObj.get("leaders_fingerprint").getAsString();

        DarkForestBrain.ParsedModel builtin;
        try (Reader r = Files.newBufferedReader(builtinPath, StandardCharsets.UTF_8)) {
            builtin = DarkForestBrain.parseAndValidateExternal(r, "builtin", "sha_builtin");
        }
        DarkForestBrain.ParsedModel mc;
        try (Reader r = Files.newBufferedReader(mcPath, StandardCharsets.UTF_8)) {
            mc = DarkForestBrain.parseAndValidateExternal(r, "mc", "sha_mc");
        }
        boolean mandateLoaded;
        try (Reader r = Files.newBufferedReader(mandatePath, StandardCharsets.UTF_8)) {
            mandateLoaded = MandateBrain.loadFromReader(r, "parity_test_mandate.json", ruleHash, leadersFp);
        }
        if (!mandateLoaded) {
            throw new AssertionError("MandateBrain failed to load test model: " + MandateBrain.getLastError());
        }

        JsonArray cases = rootObj.getAsJsonArray("cases");
        double maxErr = 0.0;
        int checks = 0;

        for (int i = 0; i < cases.size(); i++) {
            JsonObject c = cases.get(i).getAsJsonObject();
            String name = c.get("name").getAsString();
            double[] obs = toDoubleArray(c.getAsJsonArray("obs"));

            double[] gotB = builtin.logits(obs);
            double[] expB = toDoubleArray(c.getAsJsonArray("expected_builtin_logits"));
            maxErr = Math.max(maxErr, assertVec(name + "/builtin_logits", gotB, expB));
            checks += expB.length;

            double[] gotM = mc.logits(obs);
            double[] expM = toDoubleArray(c.getAsJsonArray("expected_mc_logits"));
            maxErr = Math.max(maxErr, assertVec(name + "/mc_logits", gotM, expM));
            checks += expM.length;

            JsonObject mp = c.getAsJsonObject("mandate_params");
            double[] gotFeats = MandateBrain.buildMandateFeatures(
                    c.get("profile_idx").getAsInt(),
                    c.get("mandate_idx").getAsInt(),
                    mp.get("need").getAsDouble(),
                    mp.get("feas").getAsDouble(),
                    mp.get("pref").getAsDouble(),
                    mp.get("prog").getAsDouble(),
                    mp.get("is_cur").getAsBoolean(),
                    mp.get("dip").getAsInt(),
                    mp.get("rem").getAsInt(),
                    mp.get("sup").getAsDouble(),
                    mp.get("loss").getAsDouble(),
                    mp.get("ws").getAsDouble(),
                    mp.get("rs").getAsDouble(),
                    mp.get("tg").getAsDouble(),
                    mp.get("ts").getAsDouble()
            );
            double[] expFeats = toDoubleArray(c.getAsJsonArray("expected_features"));
            maxErr = Math.max(maxErr, assertVec(name + "/mandate_features", gotFeats, expFeats));
            checks += expFeats.length;

            double gotRule = MandateBrain.ruleScore(gotFeats);
            double expRule = c.get("expected_rule_score").getAsDouble();
            maxErr = Math.max(maxErr, assertScalar(name + "/rule_score", gotRule, expRule));
            checks++;

            double gotBonus = MandateBrain.residualBonus(gotFeats);
            double expBonus = c.get("expected_residual_bonus").getAsDouble();
            maxErr = Math.max(maxErr, assertScalar(name + "/residual_bonus", gotBonus, expBonus));
            checks++;

            double gotTotal = MandateBrain.scoreCandidate(gotFeats);
            double expTotal = c.get("expected_total_score").getAsDouble();
            maxErr = Math.max(maxErr, assertScalar(name + "/total_score", gotTotal, expTotal));
            checks++;
        }

        System.out.printf("[JAVA-PYTHON PARITY] PASS: %d cases, %d numeric assertions, maxAbsErr=%.3e (tol=%.1e)%n",
                cases.size(), checks, maxErr, TOL);
    }

    private static double[] toDoubleArray(JsonArray arr) {
        double[] out = new double[arr.size()];
        for (int i = 0; i < arr.size(); i++) out[i] = arr.get(i).getAsDouble();
        return out;
    }

    private static double assertVec(String label, double[] got, double[] exp) {
        if (got == null || got.length != exp.length) {
            throw new AssertionError(label + ": length mismatch");
        }
        double max = 0.0;
        for (int i = 0; i < exp.length; i++) {
            double err = Math.abs(got[i] - exp[i]);
            if (err > TOL || !Double.isFinite(got[i])) {
                throw new AssertionError(String.format("%s[%d]: got=%.9f exp=%.9f err=%.3e", label, i, got[i], exp[i], err));
            }
            if (err > max) max = err;
        }
        return max;
    }

    private static double assertScalar(String label, double got, double exp) {
        double err = Math.abs(got - exp);
        if (err > TOL || !Double.isFinite(got)) {
            throw new AssertionError(String.format("%s: got=%.9f exp=%.9f err=%.3e", label, got, exp, err));
        }
        return err;
    }
}
