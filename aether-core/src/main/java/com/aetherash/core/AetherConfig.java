package com.aetherash.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public class AetherConfig {
    public static final int CURRENT_CONFIG_VERSION = 2;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("aether-ash.json");
    private static AetherConfig INSTANCE = new AetherConfig();

    public int configVersion = CURRENT_CONFIG_VERSION;
    public boolean enableSoulGrave = true;
    public boolean enableBloodMoon = true;
    public int bloodMoonIntervalDays = 7;
    public int bloodMoonRewardKills = 8;
    public double bossHealthMultiplier = 1.0;
    public double flareBuffRadius = 48.0;
    public int flareBuffSeconds = 20;

    // v7.2.0 Server Operations & Frontier Sandbox Fine-Grained Switches
    public double overworldPowerScale = 1.0;
    public double aiEvolutionSpeed = 1.0;
    public int frontierSimIntervalDays = 1;
    public double diplomacyFrequency = 1.0;
    public boolean enableStrongholdBuildQueue = true;
    public boolean pauseFrontierWhenEmpty = false;
    public boolean enableTermVeinRegen = true;

    public static AetherConfig get() {
        return INSTANCE;
    }

    public static void load() {
        if (Files.exists(CONFIG_PATH)) {
            try (Reader r = Files.newBufferedReader(CONFIG_PATH)) {
                AetherConfig loaded = GSON.fromJson(r, AetherConfig.class);
                if (loaded != null) {
                    loaded.configVersion = CURRENT_CONFIG_VERSION;
                    if (loaded.bloodMoonIntervalDays < 1) loaded.bloodMoonIntervalDays = 7;
                    if (loaded.bloodMoonRewardKills < 1) loaded.bloodMoonRewardKills = 8;
                    if (loaded.bossHealthMultiplier < 0.25) loaded.bossHealthMultiplier = 0.25;
                    if (loaded.bossHealthMultiplier > 10.0) loaded.bossHealthMultiplier = 10.0;
                    if (loaded.flareBuffRadius < 8.0) loaded.flareBuffRadius = 8.0;
                    if (loaded.flareBuffSeconds < 5) loaded.flareBuffSeconds = 5;
                    if (loaded.overworldPowerScale < 0.5 || loaded.overworldPowerScale > 2.0) loaded.overworldPowerScale = 1.0;
                    if (loaded.aiEvolutionSpeed < 0.25 || loaded.aiEvolutionSpeed > 3.0) loaded.aiEvolutionSpeed = 1.0;
                    if (loaded.frontierSimIntervalDays < 1 || loaded.frontierSimIntervalDays > 7) loaded.frontierSimIntervalDays = 1;
                    if (loaded.diplomacyFrequency < 0.25 || loaded.diplomacyFrequency > 3.0) loaded.diplomacyFrequency = 1.0;
                    INSTANCE = loaded;
                }
            } catch (Exception e) {
                AetherCoreMod.LOGGER.warn("[AetherConfig] Failed to read config, using defaults: {}", e.getMessage());
            }
        }
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer w = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(INSTANCE, w);
            }
        } catch (IOException e) {
            AetherCoreMod.LOGGER.warn("[AetherConfig] Failed to write config: {}", e.getMessage());
        }
    }
}
