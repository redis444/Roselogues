package com.roselogues.config;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.roselogues.RoseloguesMod;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModList;

import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class PhraseManager {
    private static final Gson GSON = new Gson();
    private static final Type MAP_TYPE = new TypeToken<Map<String, Map<String, List<String>>>>() {}.getType();

    private static final int MAX_PHRASE_LENGTH = 256;
    private static final int MAX_PHRASES_PER_CATEGORY = 64;

    private static Map<String, Map<String, List<String>>> defaultPhrases = new HashMap<>();
    private static final Map<String, Map<String, List<String>>> activePhrases = new ConcurrentHashMap<>();
    private static final Map<String, Map<String, Integer>> lastIndexByCategory = new ConcurrentHashMap<>();

    public static void loadDefaults() {
        try {
            var modFileInfo = ModList.get().getModFileById(RoseloguesMod.MOD_ID);
            if (modFileInfo != null) {
                Path resourcePath = modFileInfo.getFile().findResource("assets", RoseloguesMod.MOD_ID, "roselogues.json");
                if (Files.exists(resourcePath)) {
                    try (Reader reader = Files.newBufferedReader(resourcePath, StandardCharsets.UTF_8)) {
                        Map<String, Map<String, List<String>>> parsed = GSON.fromJson(reader, MAP_TYPE);
                        if (parsed != null) {
                            defaultPhrases = parsed;
                        }
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static List<String> getDefaultList(String lang, String category) {
        Map<String, List<String>> langMap = defaultPhrases.get(lang);
        if (langMap != null && langMap.containsKey(category)) {
            return new ArrayList<>(langMap.get(category));
        }
        return new ArrayList<>();
    }

    private static List<String> sanitizeList(List<? extends String> rawList) {
        List<String> result = new ArrayList<>(Math.min(rawList.size(), MAX_PHRASES_PER_CATEGORY));
        for (String s : rawList) {
            if (s != null && !s.isBlank()) {
                String trimmed = s.length() > MAX_PHRASE_LENGTH ? s.substring(0, MAX_PHRASE_LENGTH) : s;
                result.add(trimmed);
                if (result.size() >= MAX_PHRASES_PER_CATEGORY) {
                    break;
                }
            }
        }
        return result;
    }

    public static void syncFromConfig() {
        Map<String, List<String>> enMap = new HashMap<>();
        Map<String, List<String>> ruMap = new HashMap<>();

        for (String key : RoseloguesConfig.ALL_TRIGGERS) {
            ForgeConfigSpec.ConfigValue<List<? extends String>> enVal = RoseloguesConfig.CLIENT.phrasesEn.get(key);
            if (enVal != null) {
                enMap.put(key, sanitizeList(enVal.get()));
            }

            ForgeConfigSpec.ConfigValue<List<? extends String>> ruVal = RoseloguesConfig.CLIENT.phrasesRu.get(key);
            if (ruVal != null) {
                ruMap.put(key, sanitizeList(ruVal.get()));
            }
        }

        activePhrases.put("en", enMap);
        activePhrases.put("ru", ruMap);
        lastIndexByCategory.clear();
    }

    public static String pickPhrase(String lang, String category) {
        return pickPhrase(lang, category, ThreadLocalRandom.current().nextInt(10000));
    }

    public static String pickPhrase(String lang, String category, int seedIndex) {
        if (activePhrases.isEmpty()) {
            syncFromConfig();
        }

        String resolvedLang = activePhrases.containsKey(lang) ? lang : "en";
        Map<String, List<String>> langMap = activePhrases.get(resolvedLang);
        if (langMap == null) return null;

        List<String> list = langMap.get(category);
        if (list == null || list.isEmpty()) return null;

        int size = list.size();
        if (size == 1) return list.get(0);

        Map<String, Integer> langLastMap = lastIndexByCategory.computeIfAbsent(resolvedLang, k -> new ConcurrentHashMap<>());
        int next = Math.floorMod(seedIndex, size);
        Integer last = langLastMap.get(category);
        if (last != null && next == last) {
            next = (next + 1) % size;
        }
        langLastMap.put(category, next);
        return list.get(next);
    }
}
