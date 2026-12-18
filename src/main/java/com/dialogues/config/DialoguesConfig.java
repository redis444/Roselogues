package com.dialogues.config;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public class DialoguesConfig {
    public static final ModConfigSpec COMMON_SPEC;
    public static final Common COMMON;

    public static final ModConfigSpec CLIENT_SPEC;
    public static final Client CLIENT;

    public enum LanguageMode { AUTO, EN, RU }
    public enum VoiceType { AUTO, HARP, FLUTE, GUITAR, XYLOPHONE, BANJO, BASS }
    public enum Personality { DEFAULT, OPTIMIST, CYNIC, CAUTIOUS, RECKLESS }

    public enum TextAnimationType {
        NONE("", ""), WAVE("wave", "WaveEffect"), SHAKE("shake", "ShakeEffect"),
        WIGGLE("wiggle", "WiggleEffect"), BOUNCE("bounce", "BounceEffect"),
        RAINBOW("rainb", "RainbowEffect"), GLITCH("glitch", "GlitchEffect"),
        NEON("neon", "NeonEffect"), SWING("swing", "SwingEffect"), TURBULENCE("turb", "TurbulenceEffect");

        public final String tag;
        public final String className;

        TextAnimationType(String tag, String className) {
            this.tag = tag;
            this.className = className;
        }

        public String wrap(String text) {
            if (text == null || text.isEmpty() || tag.isEmpty()) return text;
            return "<" + tag + ">" + text + "</" + tag + ">";
        }
    }

    public static final Map<String, String> MOD_REQUIRED_TRIGGERS = Map.of(
            "thirst", "thirst", "heat", "cold_sweat", "cool_down", "cold_sweat",
            "scuba_dive", "scuba_gear", "handover_give", "handoveryouritems",
            "reply_handover", "handoveryouritems", "vial_revive", "vialofrevival", "vial_miss", "vialofrevival"
    );

    public static final List<String> ALL_TRIGGERS = List.of(
            "totem_last", "totem_used", "low_hp", "call_help", "hurt", "fall", "fire",
            "explosion", "magic", "attack", "attack_passive", "sniper_hit",
            "friendly_fire_attack", "friendly_fire_hurt", "victory", "boss_kill",
            "item_broken", "ally_death", "ally_kill", "vial_revive", "vial_miss",
            "rare_ore", "loot_chest", "eat", "eat_bad", "drink", "hand",
            "thirst", "hunger", "darkness", "warden_darkness", "poison",
            "freeze", "warm_up", "heat", "cool_down", "stuck", "scuba_dive",
            "fishing", "tame", "weather_rain", "weather_thunder",
            "dimension_nether", "dimension_end", "dimension_overworld",
            "raid_start", "raid_start_solo", "raid_victory", "raid_victory_solo",
            "raid_defeat", "raid_defeat_solo", "handover_give",
                        "biome_enter", "equip_item", "craft_item", "anvil_use", "reply_equip_item",
"idle_chat", "solo_idle",
            "reply_attack_passive", "reply_boss_kill", "reply_dimension_overworld",
            "reply_handover", "reply_help", "reply_hurt", "reply_low_hp",
            "reply_raid_start", "reply_raid_victory", "reply_rare_ore", "reply_totem"
    );

    public static final List<String> ACTIVE_TRIGGERS = buildActiveTriggers();

    private static List<String> buildActiveTriggers() {
        List<String> list = new ArrayList<>();
        for (String key : ALL_TRIGGERS) {
            String reqMod = MOD_REQUIRED_TRIGGERS.get(key);
            if (reqMod == null || ModList.get().isLoaded(reqMod)) list.add(key);
        }
        return Collections.unmodifiableList(list);
    }

    static {
        PhraseManager.loadDefaults();
        ModConfigSpec.Builder commonBuilder = new ModConfigSpec.Builder();
        COMMON = new Common(commonBuilder);
        COMMON_SPEC = commonBuilder.build();

        ModConfigSpec.Builder clientBuilder = new ModConfigSpec.Builder();
        CLIENT = new Client(clientBuilder);
        CLIENT_SPEC = clientBuilder.build();
    }
    public static class Common {
        public final ModConfigSpec.DoubleValue hearRadius;
        public final ModConfigSpec.IntValue globalCombatCooldownMs;
        public final ModConfigSpec.IntValue globalPeaceCooldownMs;
        public final ModConfigSpec.IntValue globalReplyCooldownMs;
        public final ModConfigSpec.BooleanValue treatAllPlayersAsAllies;
        public final ModConfigSpec.BooleanValue enableMultiplayerReplies;
        public final ModConfigSpec.IntValue maxBanterTurns;
        public final ModConfigSpec.IntValue replyDelayMinMs;
        public final ModConfigSpec.IntValue replyDelayMaxMs;
        public final ModConfigSpec.BooleanValue allowUnderwaterSpeechWithoutScuba;
        public final ModConfigSpec.BooleanValue allowCustomVoicesOnServer;
        public final ModConfigSpec.ConfigValue<List<? extends String>> valuableOres;
        public final ModConfigSpec.ConfigValue<List<? extends String>> bossEntities;

        public final Map<String, ModConfigSpec.BooleanValue> triggerEnabled = new HashMap<>();
        public final Map<String, ModConfigSpec.DoubleValue> triggerChances = new HashMap<>();
        public final Map<String, ModConfigSpec.IntValue> triggerCooldowns = new HashMap<>();

        private volatile Set<String> cachedValuableOres = Set.of();
        private volatile Set<String> cachedBossEntities = Set.of();

        public Common(ModConfigSpec.Builder builder) {
            builder.translation("dialogues.config.category.general").push("general");
            hearRadius = builder.translation("dialogues.config.hearRadius").defineInRange("hearRadius", 24.0, 1.0, 64.0);
            globalCombatCooldownMs = builder.translation("dialogues.config.globalCombatCooldownMs").defineInRange("globalCombatCooldownMs", 7000, 0, 120000);
            globalPeaceCooldownMs = builder.translation("dialogues.config.globalPeaceCooldownMs").defineInRange("globalPeaceCooldownMs", 14000, 0, 120000);
            globalReplyCooldownMs = builder.translation("dialogues.config.globalReplyCooldownMs").defineInRange("globalReplyCooldownMs", 3000, 0, 120000);
            treatAllPlayersAsAllies = builder.translation("dialogues.config.treatAllPlayersAsAllies").define("treatAllPlayersAsAllies", true);
            enableMultiplayerReplies = builder.translation("dialogues.config.enableMultiplayerReplies").define("enableMultiplayerReplies", true);
            maxBanterTurns = builder.translation("dialogues.config.maxBanterTurns").defineInRange("maxBanterTurns", 3, 2, 4);
            replyDelayMinMs = builder.translation("dialogues.config.replyDelayMinMs").defineInRange("replyDelayMinMs", 1500, 500, 10000);
            replyDelayMaxMs = builder.translation("dialogues.config.replyDelayMaxMs").defineInRange("replyDelayMaxMs", 3500, 500, 15000);
            allowUnderwaterSpeechWithoutScuba = builder.translation("dialogues.config.general.allowUnderwaterSpeechWithoutScuba").define("allowUnderwaterSpeechWithoutScuba", false);
            allowCustomVoicesOnServer = builder.translation("dialogues.config.general.allowCustomVoicesOnServer").define("allowCustomVoicesOnServer", true);
            valuableOres = builder.translation("dialogues.config.valuableOres").defineListAllowEmpty("valuableOres",
                    List.of("minecraft:diamond_ore", "minecraft:deepslate_diamond_ore", "minecraft:emerald_ore", "minecraft:deepslate_emerald_ore", "minecraft:ancient_debris"),
                    o -> o instanceof String);
            bossEntities = builder.translation("dialogues.config.bossEntities").defineListAllowEmpty("bossEntities",
                    List.of("minecraft:ender_dragon", "minecraft:wither", "minecraft:warden", "minecraft:elder_guardian"),
                    o -> o instanceof String);
            builder.pop();

            builder.translation("dialogues.config.category.trigger_enabled").push("trigger_enabled");
            for (String key : ACTIVE_TRIGGERS) {
                triggerEnabled.put(key, builder.translation("dialogues.config.trigger." + key).define(key, true));
            }
            builder.pop();

            builder.translation("dialogues.config.category.trigger_chances").push("trigger_chances");
            for (String key : ACTIVE_TRIGGERS) {
                double defChance = switch (key) {
                    case "solo_idle" -> 0.15;
                    case "idle_chat" -> 0.25;
                    case "drink", "eat", "fall" -> 0.50;
                    case "hurt", "attack", "attack_passive", "victory" -> 0.30;
                    case "loot_chest", "rare_ore", "fishing", "tame" -> 0.45;
                    default -> 0.65;
                };
                triggerChances.put(key, builder.translation("dialogues.config.trigger." + key).defineInRange(key, defChance, 0.0, 1.0));
            }
            builder.pop();

            builder.translation("dialogues.config.category.trigger_cooldowns").push("trigger_cooldowns");
            for (String key : ACTIVE_TRIGGERS) {
                int defCd = switch (key) {
                    case "solo_idle" -> 120000;
                    case "idle_chat" -> 90000;
                    case "totem_last", "totem_used", "ally_death", "ally_kill", "boss_kill" -> 5000;
                    case "low_hp", "call_help", "warden_darkness", "fall" -> 25000;
                    default -> 40000;
                };
                triggerCooldowns.put(key, builder.translation("dialogues.config.trigger." + key).defineInRange(key, defCd, 0, 120000));
            }
            builder.pop();
        }

        public void refreshCaches() {
            Set<String> ores = new HashSet<>();
            for (String s : valuableOres.get()) if (s != null && !s.isBlank()) ores.add(s.trim().toLowerCase(Locale.ROOT));
            cachedValuableOres = Collections.unmodifiableSet(ores);

            Set<String> bosses = new HashSet<>();
            for (String s : bossEntities.get()) if (s != null && !s.isBlank()) bosses.add(s.trim().toLowerCase(Locale.ROOT));
            cachedBossEntities = Collections.unmodifiableSet(bosses);
        }

        public boolean isTriggerEnabled(String key) {
            ModConfigSpec.BooleanValue v = triggerEnabled.get(key);
            return v != null && v.get();
        }

        public double getChance(String key) {
            ModConfigSpec.DoubleValue v = triggerChances.get(key);
            return v != null ? v.get() : 1.0;
        }

        public long getCooldownMs(String key) {
            ModConfigSpec.IntValue v = triggerCooldowns.get(key);
            return v != null ? v.get() : 15000L;
        }

        public boolean isValuableOre(ResourceLocation id) {
            if (id == null) return false;
            if (cachedValuableOres.isEmpty() && !valuableOres.get().isEmpty()) refreshCaches();
            return cachedValuableOres.contains(id.toString().toLowerCase(Locale.ROOT));
        }

        public boolean isBossEntity(ResourceLocation id) {
            if (id == null) return false;
            if (cachedBossEntities.isEmpty() && !bossEntities.get().isEmpty()) refreshCaches();
            return cachedBossEntities.contains(id.toString().toLowerCase(Locale.ROOT));
        }
    }
    public static class Client {
        public static final boolean TEXT_ANIMATOR_LOADED = ModList.get().isLoaded("textanimator");

        public final ModConfigSpec.BooleanValue enableInSingleplayer;
        public final ModConfigSpec.BooleanValue enableInMultiplayer;
        public final ModConfigSpec.EnumValue<LanguageMode> languageMode;
        public final ModConfigSpec.EnumValue<Personality> personality;

        public final ModConfigSpec.EnumValue<VoiceType> voiceType;
        public final ModConfigSpec.BooleanValue allowNetworkCustomVoices;
        public final ModConfigSpec.DoubleValue voicePitch;
        public final ModConfigSpec.DoubleValue voiceVolume;
        public final ModConfigSpec.IntValue typingSpeedTicks;
        public final ModConfigSpec.IntValue soundEveryNChars;

        public final ModConfigSpec.IntValue stayDurationTicks;
        public final ModConfigSpec.ConfigValue<String> subtitleColor;
        public final ModConfigSpec.EnumValue<TextAnimationType> textAnimation;
        public final ModConfigSpec.BooleanValue enableWorldSubtitles;
        public final ModConfigSpec.DoubleValue worldSubtitleHeight;
        public final ModConfigSpec.DoubleValue worldSubtitleScale;
        public final ModConfigSpec.IntValue worldSubtitleDistance;
        public final ModConfigSpec.IntValue ownSubtitleOffsetY;

                public final ModConfigSpec.ConfigValue<List<? extends String>> customBiomePhrases;
        public final ModConfigSpec.ConfigValue<List<? extends String>> customEquipPhrases;
        public final ModConfigSpec.ConfigValue<List<? extends String>> customCraftPhrases;
public final ModConfigSpec.ConfigValue<List<? extends String>> customOrePhrases;
        public final ModConfigSpec.ConfigValue<List<? extends String>> customKillPhrases;
        public final ModConfigSpec.ConfigValue<List<? extends String>> customHurtByPhrases;
        public final ModConfigSpec.ConfigValue<List<? extends String>> customPassiveAttackPhrases;
        public final ModConfigSpec.ConfigValue<List<? extends String>> customThoughtEntityPhrases;
        public final ModConfigSpec.ConfigValue<List<? extends String>> customThoughtItemPhrases;

        public final Map<String, ModConfigSpec.ConfigValue<List<? extends String>>> phrasesEn = new HashMap<>();
        public final Map<String, ModConfigSpec.ConfigValue<List<? extends String>>> phrasesRu = new HashMap<>();

        private volatile int cachedRgb = 0xFFFFFF;
                private volatile Map<String, List<String>> cachedBiomeMap = Map.of();
        private volatile Map<String, List<String>> cachedEquipMap = Map.of();
        private volatile Map<String, List<String>> cachedCraftMap = Map.of();
private volatile Map<String, List<String>> cachedOreMap = Map.of();
        private volatile Map<String, List<String>> cachedKillMap = Map.of();
        private volatile Map<String, List<String>> cachedHurtByMap = Map.of();
        private volatile Map<String, List<String>> cachedPassiveMap = Map.of();
        private volatile Map<String, List<String>> cachedThoughtEntityMap = Map.of();
        private volatile Map<String, List<String>> cachedThoughtItemMap = Map.of();

        public Client(ModConfigSpec.Builder builder) {
            builder.translation("dialogues.config.category.general").push("general");
            enableInSingleplayer = builder.translation("dialogues.config.enableInSingleplayer").define("enableInSingleplayer", true);
            enableInMultiplayer = builder.translation("dialogues.config.enableInMultiplayer").define("enableInMultiplayer", true);
            languageMode = builder.translation("dialogues.config.languageMode").defineEnum("languageMode", LanguageMode.AUTO);
            personality = builder.translation("dialogues.config.personality").defineEnum("personality", Personality.DEFAULT);
            builder.pop();

            builder.translation("dialogues.config.category.voice").push("voice");
            voiceType = builder.translation("dialogues.config.voiceType").defineEnum("voiceType", VoiceType.AUTO);
            allowNetworkCustomVoices = builder.translation("dialogues.config.allowNetworkCustomVoices").define("allowNetworkCustomVoices", true);
            voicePitch = builder.translation("dialogues.config.voicePitch").defineInRange("voicePitch", 1.0, 0.0, 1.5);
            voiceVolume = builder.translation("dialogues.config.voiceVolume").defineInRange("voiceVolume", 0.8, 0.0, 2.0);
            typingSpeedTicks = builder.translation("dialogues.config.typingSpeedTicks").defineInRange("typingSpeedTicks", 1, 1, 10);
            soundEveryNChars = builder.translation("dialogues.config.soundEveryNChars").defineInRange("soundEveryNChars", 2, 1, 10);
            builder.pop();

            builder.translation("dialogues.config.category.subtitles").push("subtitles");
            stayDurationTicks = builder.translation("dialogues.config.stayDurationTicks").defineInRange("stayDurationTicks", 50, 5, 200);
            subtitleColor = builder.translation("dialogues.config.subtitleColor").define("subtitleColor", "#FFFFFF", Client::isValidHex);
            textAnimation = TEXT_ANIMATOR_LOADED ? builder.translation("dialogues.config.subtitles.textAnimation").defineEnum("textAnimation", TextAnimationType.NONE) : null;
            enableWorldSubtitles = builder.translation("dialogues.config.enableWorldSubtitles").define("enableWorldSubtitles", true);
            worldSubtitleHeight = builder.translation("dialogues.config.worldSubtitleHeight").defineInRange("worldSubtitleHeight", 0.55, 0.0, 1.5);
            worldSubtitleScale = builder.translation("dialogues.config.worldSubtitleScale").defineInRange("worldSubtitleScale", 1.0, 0.5, 2.0);
            worldSubtitleDistance = builder.translation("dialogues.config.worldSubtitleDistance").defineInRange("worldSubtitleDistance", 24, 4, 64);
            ownSubtitleOffsetY = builder.translation("dialogues.config.ownSubtitleOffsetY").defineInRange("ownSubtitleOffsetY", 0, -50, 100);
            builder.pop();

            builder.translation("dialogues.config.category.custom_reactions").push("custom_reactions");
                        customBiomePhrases = builder.translation("dialogues.config.customBiomePhrases").defineListAllowEmpty("customBiomePhrases", List.of(), o -> o instanceof String);
            customEquipPhrases = builder.translation("dialogues.config.customEquipPhrases").defineListAllowEmpty("customEquipPhrases", List.of(), o -> o instanceof String);
            customCraftPhrases = builder.translation("dialogues.config.customCraftPhrases").defineListAllowEmpty("customCraftPhrases", List.of(), o -> o instanceof String);
customOrePhrases = builder.translation("dialogues.config.customOrePhrases").defineListAllowEmpty("customOrePhrases", List.of(), o -> o instanceof String);
            customKillPhrases = builder.translation("dialogues.config.customKillPhrases").defineListAllowEmpty("customKillPhrases", List.of(), o -> o instanceof String);
            customHurtByPhrases = builder.translation("dialogues.config.customHurtByPhrases").defineListAllowEmpty("customHurtByPhrases", List.of(), o -> o instanceof String);
            customPassiveAttackPhrases = builder.translation("dialogues.config.customPassiveAttackPhrases").defineListAllowEmpty("customPassiveAttackPhrases", List.of(), o -> o instanceof String);
            customThoughtEntityPhrases = builder.translation("dialogues.config.customThoughtEntityPhrases").defineListAllowEmpty("customThoughtEntityPhrases", List.of(), o -> o instanceof String);
            customThoughtItemPhrases = builder.translation("dialogues.config.customThoughtItemPhrases").defineListAllowEmpty("customThoughtItemPhrases", List.of(), o -> o instanceof String);
            builder.pop();
            Set<String> allKeys = new TreeSet<>(PhraseManager.defaultPhrases.getOrDefault("en", Map.of()).keySet());
            allKeys.addAll(PhraseManager.defaultPhrases.getOrDefault("ru", Map.of()).keySet());
            allKeys.removeIf(Client::isFilteredOutByMissingMod);

            builder.translation("dialogues.config.category.phrases_en").push("phrases_en");
            for (String key : allKeys) {
                var b = builder.translation("dialogues.config.trigger." + key);
                phrasesEn.put(key, b.defineListAllowEmpty(key, PhraseManager.getDefaultList("en", key), o -> o instanceof String));
            }
            builder.pop();

            builder.translation("dialogues.config.category.phrases_ru").push("phrases_ru");
            for (String key : allKeys) {
                var b = builder.translation("dialogues.config.trigger." + key);
                phrasesRu.put(key, b.defineListAllowEmpty(key, PhraseManager.getDefaultList("ru", key), o -> o instanceof String));
            }
            builder.pop();
        }

        private static boolean isFilteredOutByMissingMod(String key) {
            if ("drink_rain".equals(key) || "drown".equals(key)) return true;
            for (var entry : MOD_REQUIRED_TRIGGERS.entrySet()) {
                String prefix = entry.getKey();
                if (key.equals(prefix) || key.startsWith(prefix + "_")) {
                    if (!ModList.get().isLoaded(entry.getValue())) return true;
                }
            }
            return false;
        }

        public static boolean isValidHex(Object obj) {
            if (!(obj instanceof String s)) return false;
            String clean = s.trim();
            if (clean.startsWith("#")) clean = clean.substring(1);
            if (clean.length() != 6) return false;
            for (int i = 0; i < 6; i++) {
                char c = clean.charAt(i);
                boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
                if (!ok) return false;
            }
            return true;
        }

        public void refreshCaches() {
            String hex = subtitleColor.get();
            if (isValidHex(hex)) {
                String clean = hex.trim();
                if (clean.startsWith("#")) clean = clean.substring(1);
                cachedRgb = Integer.parseInt(clean, 16) & 0xFFFFFF;
            } else {
                cachedRgb = 0xFFFFFF;
            }
                        cachedBiomeMap = parseCustomMap(customBiomePhrases.get());
            cachedEquipMap = parseCustomMap(customEquipPhrases.get());
            cachedCraftMap = parseCustomMap(customCraftPhrases.get());
cachedOreMap = parseCustomMap(customOrePhrases.get());
            cachedKillMap = parseCustomMap(customKillPhrases.get());
            cachedHurtByMap = parseCustomMap(customHurtByPhrases.get());
            cachedPassiveMap = parseCustomMap(customPassiveAttackPhrases.get());
            cachedThoughtEntityMap = parseCustomMap(customThoughtEntityPhrases.get());
            cachedThoughtItemMap = parseCustomMap(customThoughtItemPhrases.get());
            PhraseManager.syncFromConfig();
        }

        private static Map<String, List<String>> parseCustomMap(List<? extends String> rawList) {
            if (rawList == null || rawList.isEmpty()) return Map.of();
            Map<String, List<String>> map = new HashMap<>();
            int totalAdded = 0;
            for (String entry : rawList) {
                if (entry == null || totalAdded >= 256) continue;
                int sep = entry.indexOf('|');
                if (sep <= 0 || sep >= entry.length() - 1) continue;
                String id = entry.substring(0, sep).trim().toLowerCase(Locale.ROOT);
                if (ResourceLocation.tryParse(id) == null || !id.contains(":")) continue;
                String phrase = entry.substring(sep + 1).trim();
                if (phrase.isEmpty()) continue;
                if (phrase.length() > 256) phrase = phrase.substring(0, 256);
                List<String> list = map.computeIfAbsent(id, k -> new ArrayList<>());
                if (list.size() < 32) {
                    list.add(phrase);
                    totalAdded++;
                }
            }
            return Collections.unmodifiableMap(map);
        }

        public int getSubtitleRgb() { return cachedRgb; }
        public TextAnimationType getTextAnimation() { return (!TEXT_ANIMATOR_LOADED || textAnimation == null) ? TextAnimationType.NONE : textAnimation.get(); }
                public List<String> getCustomBiomePhrases(ResourceLocation id) { return id == null ? List.of() : cachedBiomeMap.getOrDefault(id.toString().toLowerCase(Locale.ROOT), List.of()); }
        public List<String> getCustomEquipPhrases(ResourceLocation id) { return id == null ? List.of() : cachedEquipMap.getOrDefault(id.toString().toLowerCase(Locale.ROOT), List.of()); }
        public List<String> getCustomCraftPhrases(ResourceLocation id) { return id == null ? List.of() : cachedCraftMap.getOrDefault(id.toString().toLowerCase(Locale.ROOT), List.of()); }
public List<String> getCustomOrePhrases(ResourceLocation id) { return id == null ? List.of() : cachedOreMap.getOrDefault(id.toString().toLowerCase(Locale.ROOT), List.of()); }
        public List<String> getCustomKillPhrases(ResourceLocation id) { return id == null ? List.of() : cachedKillMap.getOrDefault(id.toString().toLowerCase(Locale.ROOT), List.of()); }
        public List<String> getCustomHurtByPhrases(ResourceLocation id) { return id == null ? List.of() : cachedHurtByMap.getOrDefault(id.toString().toLowerCase(Locale.ROOT), List.of()); }
        public List<String> getCustomPassiveAttackPhrases(ResourceLocation id) { return id == null ? List.of() : cachedPassiveMap.getOrDefault(id.toString().toLowerCase(Locale.ROOT), List.of()); }
        public List<String> getCustomThoughtEntityPhrases(ResourceLocation id) { return id == null ? List.of() : cachedThoughtEntityMap.getOrDefault(id.toString().toLowerCase(Locale.ROOT), List.of()); }
        public List<String> getCustomThoughtItemPhrases(ResourceLocation id) { return id == null ? List.of() : cachedThoughtItemMap.getOrDefault(id.toString().toLowerCase(Locale.ROOT), List.of()); }
    }
}