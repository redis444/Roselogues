package com.roselogues.config;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class RoseloguesConfig {
    public static final ForgeConfigSpec COMMON_SPEC;
    public static final Common COMMON;

    public static final ForgeConfigSpec CLIENT_SPEC;
    public static final Client CLIENT;

    public static final List<String> ALL_TRIGGERS = List.of(
            "hand", "hunger", "eat", "eat_bad", "drink", "thirst",
            "hurt", "fall", "fire", "drown", "explosion", "magic",
            "low_hp", "attack", "sniper_hit", "victory", "boss_kill",
            "totem_used", "totem_last", "item_broken",
            "darkness", "warden_darkness", "poison",
            "freeze", "warm_up", "heat", "cool_down",
            "weather_rain", "weather_thunder", "stuck",
            "fishing", "loot_chest", "rare_ore", "tame",
            "dimension_nether", "dimension_end"
    );

    private static final Map<String, Double> DEFAULT_CHANCES = Map.ofEntries(
            Map.entry("eat", 0.55),
            Map.entry("drink", 0.55),
            Map.entry("attack", 0.45),
            Map.entry("sniper_hit", 0.65),
            Map.entry("low_hp", 0.50),
            Map.entry("victory", 0.50),
            Map.entry("rare_ore", 0.35),
            Map.entry("loot_chest", 0.65),
            Map.entry("fishing", 0.60),
            Map.entry("weather_rain", 0.50),
            Map.entry("weather_thunder", 0.50)
    );

    private static final Map<String, Integer> DEFAULT_COOLDOWNS_MS = Map.ofEntries(
            Map.entry("hand", 15000),
            Map.entry("hunger", 180000),
            Map.entry("eat", 45000),
            Map.entry("eat_bad", 30000),
            Map.entry("drink", 45000),
            Map.entry("thirst", 180000),
            Map.entry("hurt", 20000),
            Map.entry("fall", 30000),
            Map.entry("fire", 35000),
            Map.entry("drown", 35000),
            Map.entry("explosion", 30000),
            Map.entry("magic", 35000),
            Map.entry("low_hp", 90000),
            Map.entry("attack", 30000),
            Map.entry("sniper_hit", 45000),
            Map.entry("victory", 60000),
            Map.entry("boss_kill", 60000),
            Map.entry("totem_used", 0),
            Map.entry("totem_last", 0),
            Map.entry("item_broken", 30000),
            Map.entry("darkness", 240000),
            Map.entry("warden_darkness", 120000),
            Map.entry("poison", 100000),
            Map.entry("freeze", 120000),
            Map.entry("warm_up", 120000),
            Map.entry("heat", 120000),
            Map.entry("cool_down", 120000),
            Map.entry("weather_rain", 240000),
            Map.entry("weather_thunder", 240000),
            Map.entry("stuck", 60000),
            Map.entry("fishing", 45000),
            Map.entry("loot_chest", 90000),
            Map.entry("rare_ore", 120000),
            Map.entry("tame", 45000),
            Map.entry("dimension_nether", 240000),
            Map.entry("dimension_end", 240000)
    );

    static {
        ForgeConfigSpec.Builder commonBuilder = new ForgeConfigSpec.Builder();
        COMMON = new Common(commonBuilder);
        COMMON_SPEC = commonBuilder.build();

        ForgeConfigSpec.Builder clientBuilder = new ForgeConfigSpec.Builder();
        CLIENT = new Client(clientBuilder);
        CLIENT_SPEC = clientBuilder.build();
    }
    public static class Common {
        public final ForgeConfigSpec.DoubleValue hearRadius;
        public final ForgeConfigSpec.IntValue globalCombatCooldownMs;
        public final ForgeConfigSpec.IntValue globalPeaceCooldownMs;
        public final Map<String, ForgeConfigSpec.DoubleValue> triggerChances = new HashMap<>();
        public final Map<String, ForgeConfigSpec.IntValue> triggerCooldowns = new HashMap<>();

        public Common(ForgeConfigSpec.Builder builder) {
            builder.push("general");
            hearRadius = builder
                    .comment("Distance in blocks within which nearby players can see and hear another player's dialogue.")
                    .defineInRange("hearRadius", 16.0, 1.0, 64.0);
            globalCombatCooldownMs = builder
                    .comment("Global anti-spam cooldown (in milliseconds) between combat dialogues.")
                    .defineInRange("globalCombatCooldownMs", 6000, 0, 120000);
            globalPeaceCooldownMs = builder
                    .comment("Global anti-spam cooldown (in milliseconds) between peaceful dialogues.")
                    .defineInRange("globalPeaceCooldownMs", 9000, 0, 120000);
            builder.pop();

            builder.push("trigger_chances");
            for (String key : ALL_TRIGGERS) {
                double defChance = DEFAULT_CHANCES.getOrDefault(key, 1.0);
                triggerChances.put(key, builder.defineInRange(key, defChance, 0.0, 1.0));
            }
            builder.pop();

            builder.push("trigger_cooldowns");
            for (String key : ALL_TRIGGERS) {
                int defCd = DEFAULT_COOLDOWNS_MS.getOrDefault(key, 30000);
                triggerCooldowns.put(key, builder
                        .comment("Cooldown in milliseconds for trigger: " + key)
                        .defineInRange(key, defCd, 0, 600000));
            }
            builder.pop();
        }

        public double getChance(String key) {
            ForgeConfigSpec.DoubleValue val = triggerChances.get(key);
            return val != null ? val.get() : 1.0;
        }

        public long getCooldownMs(String key) {
            ForgeConfigSpec.IntValue val = triggerCooldowns.get(key);
            return val != null ? val.get().longValue() : 30000L;
        }
    }

    public static class Client {
        public final ForgeConfigSpec.BooleanValue enableInSingleplayer;
        public final ForgeConfigSpec.BooleanValue enableInMultiplayer;
        public final ForgeConfigSpec.ConfigValue<String> languageMode;
        public final ForgeConfigSpec.ConfigValue<String> voiceType;
        public final ForgeConfigSpec.DoubleValue voicePitch;
        public final ForgeConfigSpec.DoubleValue voiceVolume;
        public final ForgeConfigSpec.IntValue typingSpeedTicks;
        public final ForgeConfigSpec.IntValue soundEveryNChars;
        public final ForgeConfigSpec.IntValue stayDurationTicks;
        public final ForgeConfigSpec.IntValue ownSubtitleOffsetY;
        public final ForgeConfigSpec.BooleanValue enableWorldSubtitles;
        public final ForgeConfigSpec.DoubleValue worldSubtitleHeight;
        public final ForgeConfigSpec.DoubleValue worldSubtitleScale;
        public final ForgeConfigSpec.IntValue worldSubtitleDistance;

        public final Map<String, ForgeConfigSpec.ConfigValue<List<? extends String>>> phrasesEn = new HashMap<>();
        public final Map<String, ForgeConfigSpec.ConfigValue<List<? extends String>>> phrasesRu = new HashMap<>();

        public Client(ForgeConfigSpec.Builder builder) {
            builder.push("audio_and_display");
            enableInSingleplayer = builder
                    .comment("Enable or disable Roselogues dialogues in singleplayer worlds.")
                    .define("enableInSingleplayer", true);
            enableInMultiplayer = builder
                    .comment("Enable or disable Roselogues dialogues on multiplayer servers.")
                    .define("enableInMultiplayer", true);
            languageMode = builder
                    .comment("Dialogue language: 'auto' (follows Minecraft language), 'en', or 'ru'.")
                    .define("languageMode", "auto");
            voiceType = builder
                    .comment("Voice instrument: 'auto' (by player UUID), 'harp', 'flute', 'guitar', 'xylophone', 'banjo', or 'bass'.")
                    .define("voiceType", "auto");
            voicePitch = builder
                    .comment("Voice pitch override (0.0 = automatic by voiceType, or 0.5 - 1.5 for custom pitch).")
                    .defineInRange("voicePitch", 0.0, 0.0, 1.5);
            voiceVolume = builder
                    .comment("Voice note-block sound volume (0.0 = muted, 0.65 = default, 2.0 = max).")
                    .defineInRange("voiceVolume", 0.65, 0.0, 2.0);
            typingSpeedTicks = builder
                    .comment("Ticks per character when typing text (1 = fast default, 2 = slower).")
                    .defineInRange("typingSpeedTicks", 1, 1, 10);
            soundEveryNChars = builder
                    .comment("Play voice sound every N spoken characters (2 = default, 1 = every letter).")
                    .defineInRange("soundEveryNChars", 2, 1, 10);
            stayDurationTicks = builder
                    .comment("Extra ticks the full message stays on screen after finishing typing.")
                    .defineInRange("stayDurationTicks", 35, 5, 200);
            ownSubtitleOffsetY = builder
                    .comment("Vertical pixel offset for your own Action Bar subtitle (positive = higher, negative = lower).")
                    .defineInRange("ownSubtitleOffsetY", 0, -50, 100);
            enableWorldSubtitles = builder
                    .comment("Show 2D dialogue subtitles over other players in multiplayer.")
                    .define("enableWorldSubtitles", true);
            worldSubtitleHeight = builder
                    .comment("Vertical anchor height on player model (0.5 = waist, 0.72 = chest, 1.15 = above head).")
                    .defineInRange("worldSubtitleHeight", 0.72, 0.0, 1.5);
            worldSubtitleScale = builder
                    .comment("Font scale for other players' dialogue subtitles.")
                    .defineInRange("worldSubtitleScale", 1.0, 0.5, 2.0);
            worldSubtitleDistance = builder
                    .comment("Maximum distance in blocks to render other players' subtitles.")
                    .defineInRange("worldSubtitleDistance", 16, 4, 64);
            builder.pop();

            builder.push("phrases_en");
            for (String key : ALL_TRIGGERS) {
                List<String> defList = PhraseManager.getDefaultList("en", key);
                phrasesEn.put(key, builder.defineListAllowEmpty(
                        List.of(key),
                        () -> defList,
                        obj -> obj instanceof String
                ));
            }
            builder.pop();

            builder.push("phrases_ru");
            for (String key : ALL_TRIGGERS) {
                List<String> defList = PhraseManager.getDefaultList("ru", key);
                phrasesRu.put(key, builder.defineListAllowEmpty(
                        List.of(key),
                        () -> defList,
                        obj -> obj instanceof String
                ));
            }
            builder.pop();
        }
    }
}
