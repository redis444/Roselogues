package com.roselogues.config;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModList;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class RoseloguesConfig {
    public static final ForgeConfigSpec COMMON_SPEC;
    public static final Common COMMON;

    public static final ForgeConfigSpec CLIENT_SPEC;
    public static final Client CLIENT;

    public enum LanguageMode {
        AUTO, EN, RU
    }

    public enum VoiceType {
        AUTO, HARP, FLUTE, GUITAR, XYLOPHONE, BANJO, BASS
    }

    public enum TextAnimationType {
        NONE("", ""),
        WAVE("wave", "WaveEffect"),
        SHAKE("shake", "ShakeEffect"),
        WIGGLE("wiggle", "WiggleEffect"),
        BOUNCE("bounce", "BounceEffect"),
        RAINBOW("rainb", "RainbowEffect"),
        GLITCH("glitch", "GlitchEffect"),
        NEON("neon", "NeonEffect"),
        SWING("swing", "SwingEffect"),
        TURBULENCE("turb", "TurbulenceEffect");

        public final String tag;
        public final String className;

        TextAnimationType(String tag, String className) {
            this.tag = tag;
            this.className = className;
        }

        public static String classNameFromTag(String rawTag) {
            if (rawTag == null || rawTag.isEmpty()) return "";
            String lower = rawTag.toLowerCase(Locale.ROOT).trim();
            for (TextAnimationType type : values()) {
                if (type.tag.equals(lower) || type.name().toLowerCase(Locale.ROOT).equals(lower)) {
                    return type.className;
                }
            }
            return "";
        }
    }
    public static final List<String> ALL_TRIGGERS = List.of(
            "hand", "hunger", "eat", "eat_bad", "drink", "thirst",
            "hurt", "fall", "fire", "drown", "explosion", "magic",
            "low_hp", "attack", "sniper_hit", "victory", "boss_kill",
            "totem_used", "totem_last", "item_broken",
            "darkness", "warden_darkness", "poison",
            "freeze", "warm_up", "heat", "cool_down",
            "weather_rain", "weather_thunder", "stuck",
            "fishing", "loot_chest", "rare_ore", "tame",
            "dimension_nether", "dimension_end",
            "raid_start", "raid_victory", "raid_defeat",
            "reply_raid_start", "reply_raid_victory",
            "ally_death", "ally_kill", "idle_chat",
            "call_help", "reply_help",
            "friendly_fire_attack", "friendly_fire_hurt",
            "handover_give", "reply_handover",
            "reply_hurt", "reply_low_hp", "reply_rare_ore", "reply_boss_kill", "reply_totem",
            "vial_revive", "vial_miss"
    );

    public static final Map<String, String> TRIGGER_LABELS = Map.ofEntries(
            Map.entry("hand", "Hand Drinking (Crouch + Empty Hand at Water)"),
            Map.entry("hunger", "Low Hunger Warning"),
            Map.entry("eat", "Eating Normal Food"),
            Map.entry("eat_bad", "Eating Raw or Rotten Food"),
            Map.entry("drink", "Drinking Water / Potions"),
            Map.entry("thirst", "High Thirst Warning (Thirst Mod)"),
            Map.entry("hurt", "Taking Combat Damage"),
            Map.entry("fall", "Taking Fall Damage"),
            Map.entry("fire", "Burning / Lava Damage"),
            Map.entry("drown", "Drowning / Suffocating"),
            Map.entry("explosion", "Nearby Explosion"),
            Map.entry("magic", "Magic / Wither / Thorns Damage"),
            Map.entry("low_hp", "Critical Low Health"),
            Map.entry("attack", "Attacking an Enemy"),
            Map.entry("sniper_hit", "Long-Range Ranged Hit (25+ Blocks)"),
            Map.entry("victory", "Combat Victory (Last Enemy Defeated)"),
            Map.entry("boss_kill", "Boss Defeated"),
            Map.entry("totem_used", "Totem of Undying Activated"),
            Map.entry("totem_last", "Last Totem Activated (None Left)"),
            Map.entry("item_broken", "Tool or Armor Broken"),
            Map.entry("darkness", "Complete Darkness Warning"),
            Map.entry("warden_darkness", "Warden Darkness Effect"),
            Map.entry("poison", "Poison or Wither Effect"),
            Map.entry("freeze", "Freezing / Extreme Cold"),
            Map.entry("warm_up", "Warming Up After Cold"),
            Map.entry("heat", "Overheating (Cold Sweat Mod)"),
            Map.entry("cool_down", "Cooling Down After Heat"),
            Map.entry("weather_rain", "Rain Started"),
            Map.entry("weather_thunder", "Thunderstorm Started"),
            Map.entry("stuck", "Stuck in Cobweb or Berry Bush"),
            Map.entry("fishing", "Caught Item While Fishing"),
            Map.entry("loot_chest", "Opened Unexplored Loot Chest"),
            Map.entry("rare_ore", "Mined Diamond or Ancient Debris"),
            Map.entry("tame", "Tamed an Animal"),
            Map.entry("dimension_nether", "Entered The Nether"),
            Map.entry("dimension_end", "Entered The End"),
            Map.entry("raid_start", "Village Raid Started"),
            Map.entry("raid_victory", "Village Raid Victory"),
            Map.entry("raid_defeat", "Village Raid Defeat"),
            Map.entry("reply_raid_start", "Reply to Ally on Raid Start"),
            Map.entry("reply_raid_victory", "Reply to Ally on Raid Victory"),
            Map.entry("ally_death", "Nearby Ally Died (Multiplayer)"),
            Map.entry("ally_kill", "Accidentally Killed an Ally (Multiplayer)"),
            Map.entry("idle_chat", "Casual Banter Near Ally (Multiplayer)"),
            Map.entry("call_help", "Calling Nearby Ally for Help (Multiplayer)"),
            Map.entry("reply_help", "Reply to Ally Calling for Help"),
            Map.entry("friendly_fire_attack", "Accidentally Hit an Ally"),
            Map.entry("friendly_fire_hurt", "Accidentally Hit by an Ally"),
            Map.entry("handover_give", "Handed Item to Ally (Hand Over Your Items)"),
            Map.entry("reply_handover", "Reply to Receiving Item from Ally"),
            Map.entry("reply_hurt", "Reply to Ally Taking Damage"),
            Map.entry("reply_low_hp", "Reply to Ally Low Health"),
            Map.entry("reply_rare_ore", "Reply to Ally Finding Rare Ore"),
            Map.entry("reply_boss_kill", "Reply to Ally Killing a Boss"),
            Map.entry("reply_totem", "Reply to Ally Using a Totem"),
            Map.entry("vial_revive", "Revived Ally with Vial of Revival"),
            Map.entry("vial_miss", "Threw Vial of Revival at Nobody")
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
            Map.entry("weather_thunder", 0.50),
            Map.entry("raid_start", 1.0),
            Map.entry("raid_victory", 1.0),
            Map.entry("raid_defeat", 1.0),
            Map.entry("reply_raid_start", 0.80),
            Map.entry("reply_raid_victory", 0.85),
            Map.entry("ally_death", 0.85),
            Map.entry("ally_kill", 1.0),
            Map.entry("idle_chat", 0.35),
            Map.entry("call_help", 0.70),
            Map.entry("reply_help", 0.80),
            Map.entry("friendly_fire_attack", 0.75),
            Map.entry("friendly_fire_hurt", 0.75),
            Map.entry("handover_give", 0.80),
            Map.entry("reply_handover", 0.85),
            Map.entry("reply_hurt", 0.45),
            Map.entry("reply_low_hp", 0.60),
            Map.entry("reply_rare_ore", 0.65),
            Map.entry("reply_boss_kill", 0.80),
            Map.entry("reply_totem", 0.75),
            Map.entry("vial_revive", 1.0),
            Map.entry("vial_miss", 0.85)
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
            Map.entry("dimension_end", 240000),
            Map.entry("raid_start", 60000),
            Map.entry("raid_victory", 60000),
            Map.entry("raid_defeat", 60000),
            Map.entry("reply_raid_start", 60000),
            Map.entry("reply_raid_victory", 60000),
            Map.entry("ally_death", 15000),
            Map.entry("ally_kill", 10000),
            Map.entry("idle_chat", 180000),
            Map.entry("call_help", 45000),
            Map.entry("reply_help", 35000),
            Map.entry("friendly_fire_attack", 20000),
            Map.entry("friendly_fire_hurt", 20000),
            Map.entry("handover_give", 15000),
            Map.entry("reply_handover", 15000),
            Map.entry("reply_hurt", 30000),
            Map.entry("reply_low_hp", 45000),
            Map.entry("reply_rare_ore", 60000),
            Map.entry("reply_boss_kill", 60000),
            Map.entry("reply_totem", 30000),
            Map.entry("vial_revive", 5000),
            Map.entry("vial_miss", 10000)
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
        public final ForgeConfigSpec.IntValue globalReplyCooldownMs;
        public final ForgeConfigSpec.BooleanValue enableMultiplayerReplies;
        public final ForgeConfigSpec.BooleanValue treatAllPlayersAsAllies;
        public final ForgeConfigSpec.IntValue replyDelayMinMs;
        public final ForgeConfigSpec.IntValue replyDelayMaxMs;
        public final ForgeConfigSpec.ConfigValue<List<? extends String>> bossEntities;
        public final Map<String, ForgeConfigSpec.BooleanValue> triggerEnabled = new HashMap<>();
        public final Map<String, ForgeConfigSpec.DoubleValue> triggerChances = new HashMap<>();
        public final Map<String, ForgeConfigSpec.IntValue> triggerCooldowns = new HashMap<>();

        private volatile Set<String> cachedBossIds = Set.of(
                "minecraft:ender_dragon", "minecraft:wither",
                "minecraft:warden", "minecraft:elder_guardian"
        );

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
            globalReplyCooldownMs = builder
                    .comment("Global anti-spam cooldown (in milliseconds) between multiplayer reply dialogues.")
                    .defineInRange("globalReplyCooldownMs", 15000, 0, 120000);
            enableMultiplayerReplies = builder
                    .comment("Allow nearby players to automatically reply to each other's dialogues in multiplayer.")
                    .define("enableMultiplayerReplies", true);
            treatAllPlayersAsAllies = builder
                    .comment("Treat all nearby players as allies for friendly-fire, help calls, and ally death reactions when no scoreboard team is set.")
                    .define("treatAllPlayersAsAllies", true);
            replyDelayMinMs = builder
                    .comment("Minimum natural delay (ms) before a nearby player replies to a dialogue.")
                    .defineInRange("replyDelayMinMs", 1500, 500, 10000);
            replyDelayMaxMs = builder
                    .comment("Maximum natural delay (ms) before a nearby player replies to a dialogue.")
                    .defineInRange("replyDelayMaxMs", 2500, 500, 15000);
            bossEntities = builder
                    .comment("List of entity IDs that trigger the 'Boss Defeated' dialogue upon killing them.")
                    .defineListAllowEmpty(
                            List.of("bossEntities"),
                            () -> List.of(
                                    "minecraft:ender_dragon",
                                    "minecraft:wither",
                                    "minecraft:warden",
                                    "minecraft:elder_guardian"
                            ),
                            obj -> obj instanceof String s && !s.isBlank()
                    );
            builder.pop();

            builder.push("trigger_enabled");
            for (String key : ALL_TRIGGERS) {
                String label = TRIGGER_LABELS.getOrDefault(key, key);
                triggerEnabled.put(key, builder
                        .comment("Enable or disable: " + label)
                        .translation("roselogues.config.trigger." + key)
                        .define(key, true));
            }
            builder.pop();

            builder.push("trigger_chances");
            for (String key : ALL_TRIGGERS) {
                String label = TRIGGER_LABELS.getOrDefault(key, key);
                double defChance = DEFAULT_CHANCES.getOrDefault(key, 1.0);
                triggerChances.put(key, builder
                        .comment("Trigger probability (0.0 to 1.0) for: " + label)
                        .translation("roselogues.config.trigger." + key)
                        .defineInRange(key, defChance, 0.0, 1.0));
            }
            builder.pop();

            builder.push("trigger_cooldowns");
            for (String key : ALL_TRIGGERS) {
                String label = TRIGGER_LABELS.getOrDefault(key, key);
                int defCd = DEFAULT_COOLDOWNS_MS.getOrDefault(key, 30000);
                triggerCooldowns.put(key, builder
                        .comment("Cooldown in milliseconds for: " + label)
                        .translation("roselogues.config.trigger." + key)
                        .defineInRange(key, defCd, 0, 600000));
            }
            builder.pop();
        }

        public void refreshBossCache() {
            Set<String> next = new HashSet<>();
            for (String raw : bossEntities.get()) {
                if (raw != null && !raw.isBlank()) {
                    next.add(raw.trim().toLowerCase(Locale.ROOT));
                }
            }
            cachedBossIds = Set.copyOf(next);
        }

        public boolean isBossEntity(String entityId) {
            return entityId != null && cachedBossIds.contains(entityId.toLowerCase(Locale.ROOT));
        }

        public boolean isTriggerEnabled(String key) {
            ForgeConfigSpec.BooleanValue val = triggerEnabled.get(key);
            return val == null || val.get();
        }

        public double getChance(String key) {
            if (!isTriggerEnabled(key)) return 0.0;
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
        public final ForgeConfigSpec.EnumValue<LanguageMode> languageMode;
        public final ForgeConfigSpec.EnumValue<VoiceType> voiceType;
        public final ForgeConfigSpec.DoubleValue voicePitch;
        public final ForgeConfigSpec.DoubleValue voiceVolume;
        public final ForgeConfigSpec.IntValue typingSpeedTicks;
        public final ForgeConfigSpec.IntValue soundEveryNChars;
        public final ForgeConfigSpec.IntValue stayDurationTicks;
        public final ForgeConfigSpec.IntValue ownSubtitleOffsetY;
        public final ForgeConfigSpec.ConfigValue<String> subtitleColor;
        public final ForgeConfigSpec.EnumValue<TextAnimationType> textAnimation;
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
                    .comment("Dialogue language: AUTO (follows Minecraft language), EN, or RU.")
                    .defineEnum("languageMode", LanguageMode.AUTO);
            voiceType = builder
                    .comment("Voice instrument: AUTO (by player UUID), HARP, FLUTE, GUITAR, XYLOPHONE, BANJO, or BASS.")
                    .defineEnum("voiceType", VoiceType.AUTO);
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
            subtitleColor = builder
                    .comment("Dialogue subtitle text color in HEX format (e.g., #FFFFFF, #FFAA00, #55FFFF).")
                    .define("subtitleColor", "#FFFFFF", obj -> obj instanceof String s && isValidHex(s));
            if (ModList.get().isLoaded("textanimator")) {
                textAnimation = builder
                        .comment("Text animation effect when TextAnimator mod is installed: NONE, WAVE, SHAKE, WIGGLE, BOUNCE, RAINBOW, GLITCH, NEON, SWING, or TURBULENCE.")
                        .defineEnum("textAnimation", TextAnimationType.NONE);
            } else {
                textAnimation = null;
            }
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
                String label = TRIGGER_LABELS.getOrDefault(key, key);
                List<String> defList = PhraseManager.getDefaultList("en", key);
                phrasesEn.put(key, builder
                        .comment("English phrases for: " + label)
                        .translation("roselogues.config.trigger." + key)
                        .defineListAllowEmpty(
                                List.of(key),
                                () -> defList,
                                obj -> obj instanceof String
                        ));
            }
            builder.pop();

            builder.push("phrases_ru");
            for (String key : ALL_TRIGGERS) {
                String label = TRIGGER_LABELS.getOrDefault(key, key);
                List<String> defList = PhraseManager.getDefaultList("ru", key);
                phrasesRu.put(key, builder
                        .comment("Russian phrases for: " + label)
                        .translation("roselogues.config.trigger." + key)
                        .defineListAllowEmpty(
                                List.of(key),
                                () -> defList,
                                obj -> obj instanceof String
                        ));
            }
            builder.pop();
        }

        public static boolean isValidHex(String raw) {
            if (raw == null) return false;
            String clean = raw.trim();
            if (clean.startsWith("#")) clean = clean.substring(1);
            if (clean.length() != 6) return false;
            for (int i = 0; i < 6; i++) {
                char c = clean.charAt(i);
                boolean isDigit = (c >= '0' && c <= '9');
                boolean isUpper = (c >= 'A' && c <= 'F');
                boolean isLower = (c >= 'a' && c <= 'f');
                if (!isDigit && !isUpper && !isLower) return false;
            }
            return true;
        }

        public int getSubtitleRgb() {
            String raw = subtitleColor.get();
            if (!isValidHex(raw)) return 0xFFFFFF;
            String clean = raw.trim();
            if (clean.startsWith("#")) clean = clean.substring(1);
            try {
                return Integer.parseInt(clean, 16) & 0xFFFFFF;
            } catch (NumberFormatException e) {
                return 0xFFFFFF;
            }
        }
    }
}
