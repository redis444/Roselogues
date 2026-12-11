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

        public final ForgeConfigSpec.DoubleValue chanceEat;
        public final ForgeConfigSpec.DoubleValue chanceAttack;
        public final ForgeConfigSpec.DoubleValue chanceSniperHit;
        public final ForgeConfigSpec.DoubleValue chanceLowHp;
        public final ForgeConfigSpec.DoubleValue chanceVictory;
        public final ForgeConfigSpec.DoubleValue chanceRareOre;
        public final ForgeConfigSpec.DoubleValue chanceLootChest;
        public final ForgeConfigSpec.DoubleValue chanceFishing;
        public final ForgeConfigSpec.DoubleValue chanceWeather;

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
            chanceEat = builder.defineInRange("chanceEat", 0.55, 0.0, 1.0);
            chanceAttack = builder.defineInRange("chanceAttack", 0.25, 0.0, 1.0);
            chanceSniperHit = builder.defineInRange("chanceSniperHit", 0.65, 0.0, 1.0);
            chanceLowHp = builder.defineInRange("chanceLowHp", 0.50, 0.0, 1.0);
            chanceVictory = builder.defineInRange("chanceVictory", 0.50, 0.0, 1.0);
            chanceRareOre = builder.defineInRange("chanceRareOre", 0.35, 0.0, 1.0);
            chanceLootChest = builder.defineInRange("chanceLootChest", 0.65, 0.0, 1.0);
            chanceFishing = builder.defineInRange("chanceFishing", 0.60, 0.0, 1.0);
            chanceWeather = builder.defineInRange("chanceWeather", 0.50, 0.0, 1.0);
            builder.pop();
        }
    }

    public static class Client {
        public final ForgeConfigSpec.BooleanValue enabled;
        public final ForgeConfigSpec.ConfigValue<String> languageMode;
        public final ForgeConfigSpec.DoubleValue voiceVolume;
        public final ForgeConfigSpec.IntValue typingSpeedTicks;
        public final ForgeConfigSpec.IntValue soundEveryNChars;
        public final ForgeConfigSpec.IntValue stayDurationTicks;
        public final ForgeConfigSpec.DoubleValue chanceDrink;

        public final Map<String, ForgeConfigSpec.ConfigValue<List<? extends String>>> phrasesEn = new HashMap<>();
        public final Map<String, ForgeConfigSpec.ConfigValue<List<? extends String>>> phrasesRu = new HashMap<>();

        public Client(ForgeConfigSpec.Builder builder) {
            builder.push("audio_and_display");
            enabled = builder
                    .comment("Enable or disable Roselogues dialogues on the client.")
                    .define("enabled", true);
            languageMode = builder
                    .comment("Dialogue language: 'auto' (follows Minecraft language), 'en', or 'ru'.")
                    .define("languageMode", "auto");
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
            chanceDrink = builder
                    .comment("Probability (0.0 - 1.0) to trigger 'drink' dialogue when thirst increases.")
                    .defineInRange("chanceDrink", 0.55, 0.0, 1.0);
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
