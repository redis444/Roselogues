package com.roselogues.config;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.slf4j.Logger;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PhraseManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_PHRASE_LENGTH = 256;
    private static final int MAX_PHRASES_PER_CATEGORY = 64;

    static volatile Map<String, Map<String, List<String>>> defaultPhrases = Map.of();
    private static volatile Map<String, Map<String, List<String>>> activePhrases = Map.of();
    private static volatile Map<String, Map<String, List<String>>> roseGoldLorePhrases = Map.of();

    private static List<String> sanitizeList(List<? extends String> raw) {
        if (raw == null || raw.isEmpty()) return Collections.emptyList();
        List<String> clean = new ArrayList<>();
        for (String s : raw) {
            if (s == null) continue;
            String trimmed = s.trim();
            if (trimmed.isEmpty()) continue;
            if (trimmed.length() > MAX_PHRASE_LENGTH) {
                trimmed = trimmed.substring(0, MAX_PHRASE_LENGTH);
            }
            clean.add(trimmed);
            if (clean.size() >= MAX_PHRASES_PER_CATEGORY) break;
        }
        return Collections.unmodifiableList(clean);
    }

    private static Map<String, Map<String, List<String>>> loadJsonResource(String path) {
        try (InputStream is = PhraseManager.class.getResourceAsStream(path)) {
            if (is == null) return Map.of();
            InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8);
            Type type = new TypeToken<Map<String, Map<String, List<String>>>>() {}.getType();
            Map<String, Map<String, List<String>>> parsed = new Gson().fromJson(reader, type);
            if (parsed == null || parsed.isEmpty()) return Map.of();

            Map<String, Map<String, List<String>>> sanitizedMap = new HashMap<>();
            for (var langEntry : parsed.entrySet()) {
                Map<String, List<String>> catMap = new HashMap<>();
                if (langEntry.getValue() != null) {
                    for (var catEntry : langEntry.getValue().entrySet()) {
                        catMap.put(catEntry.getKey(), sanitizeList(catEntry.getValue()));
                    }
                }
                sanitizedMap.put(langEntry.getKey(), Collections.unmodifiableMap(catMap));
            }
            return Collections.unmodifiableMap(sanitizedMap);
        } catch (Exception e) {
            LOGGER.error("Roselogues: failed to parse {}", path, e);
            return Map.of();
        }
    }

    public static void loadDefaults() {
        defaultPhrases = loadJsonResource("/assets/roselogues/roselogues.json");
        activePhrases = defaultPhrases;
        roseGoldLorePhrases = loadJsonResource("/assets/roselogues/rosegold_lore.json");
    }

    public static List<String> getDefaultList(String lang, String category) {
        Map<String, List<String>> langMap = defaultPhrases.get(lang);
        if (langMap == null) return new ArrayList<>();
        List<String> list = langMap.get(category);
        return list != null ? new ArrayList<>(list) : new ArrayList<>();
    }

    public static void syncFromConfig() {
        Map<String, Map<String, List<String>>> next = new HashMap<>();
        next.put("en", readLangMap(RoseloguesConfig.CLIENT.phrasesEn, "en"));
        next.put("ru", readLangMap(RoseloguesConfig.CLIENT.phrasesRu, "ru"));
        activePhrases = Collections.unmodifiableMap(next);
    }

    private static Map<String, List<String>> readLangMap(Map<String, ModConfigSpec.ConfigValue<List<? extends String>>> configMap, String lang) {
        Map<String, List<String>> result = new HashMap<>();
        Map<String, List<String>> defaultsForLang = defaultPhrases.getOrDefault(lang, Map.of());
        for (var defEntry : defaultsForLang.entrySet()) {
            result.put(defEntry.getKey(), defEntry.getValue());
        }
        for (var entry : configMap.entrySet()) {
            List<String> clean = sanitizeList(entry.getValue().get());
            if (!clean.isEmpty()) {
                result.put(entry.getKey(), clean);
            }
        }
        return Collections.unmodifiableMap(result);
    }

    public static String pickPhrase(String lang, String category, String personality, ResourceLocation targetId, int seedIndex) {
        if (targetId != null) {
            List<String> custom = switch (category) {
                case "rare_ore" -> RoseloguesConfig.CLIENT.getCustomOrePhrases(targetId);
                case "biome_enter" -> RoseloguesConfig.CLIENT.getCustomBiomePhrases(targetId);
                case "equip_item" -> RoseloguesConfig.CLIENT.getCustomEquipPhrases(targetId);
                case "craft_item", "anvil_use" -> RoseloguesConfig.CLIENT.getCustomCraftPhrases(targetId);
                case "attack", "victory", "boss_kill" -> RoseloguesConfig.CLIENT.getCustomKillPhrases(targetId);
                case "hurt" -> RoseloguesConfig.CLIENT.getCustomHurtByPhrases(targetId);
                case "attack_passive" -> RoseloguesConfig.CLIENT.getCustomPassiveAttackPhrases(targetId);
                default -> null;
            };
            if (custom != null && !custom.isEmpty()) {
                return custom.get(Math.floorMod(seedIndex, custom.size()));
            }
        }

        boolean isBanterCat = "idle_chat".equals(category) || category.startsWith("banter_step_");
        Map<String, List<String>> langMap = activePhrases.getOrDefault(lang, activePhrases.get("en"));
        if (langMap == null) return null;

        List<String> basePool = List.of();
        if (personality != null && !"default".equalsIgnoreCase(personality)) {
            List<String> persList = langMap.get(category + "_" + personality.toLowerCase(Locale.ROOT));
            if (persList != null && !persList.isEmpty()) {
                basePool = persList;
            }
        }
        if (basePool.isEmpty()) {
            List<String> baseList = langMap.get(category);
            if (baseList != null) basePool = baseList;
        }

        if (RoseloguesConfig.COMMON.enableRoseGoldLore.get() && !isBanterCat) {
            Map<String, List<String>> loreLang = roseGoldLorePhrases.getOrDefault(lang, roseGoldLorePhrases.get("en"));
            List<String> loreList = (loreLang != null) ? loreLang.get(category) : null;
            if (loreList != null && !loreList.isEmpty()) {
                int total = basePool.size() + loreList.size();
                int idx = Math.floorMod(seedIndex, total);
                return idx < basePool.size() ? basePool.get(idx) : loreList.get(idx - basePool.size());
            }
        }

        if (basePool.isEmpty()) return null;
        return basePool.get(Math.floorMod(seedIndex, basePool.size()));
    }
}