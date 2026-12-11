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

    private static Map<String, Map<String, List<String>>> defaultPhrases = new HashMap<>();
    private static final Map<String, Map<String, List<String>>> activePhrases = new ConcurrentHashMap<>();
    private static final Map<String, Integer> lastIndexByCategory = new ConcurrentHashMap<>();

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

    public static void syncFromConfig() {
        Map<String, List<String>> enMap = new HashMap<>();
        Map<String, List<String>> ruMap = new HashMap<>();

        for (String key : RoseloguesConfig.ALL_TRIGGERS) {
            ForgeConfigSpec.ConfigValue<List<? extends String>> enVal = RoseloguesConfig.CLIENT.phrasesEn.get(key);
            if (enVal != null) {
                List<String> list = new ArrayList<>();
                for (String s : enVal.get()) {
                    if (s != null && !s.isBlank()) list.add(s);
                }
                enMap.put(key, list);
            }

            ForgeConfigSpec.ConfigValue<List<? extends String>> ruVal = RoseloguesConfig.CLIENT.phrasesRu.get(key);
            if (ruVal != null) {
                List<String> list = new ArrayList<>();
                for (String s : ruVal.get()) {
                    if (s != null && !s.isBlank()) list.add(s);
                }
                ruMap.put(key, list);
            }
        }

        activePhrases.put("en", enMap);
        activePhrases.put("ru", ruMap);
    }

    public static String pickPhrase(String lang, String category) {
        if (activePhrases.isEmpty()) {
            syncFromConfig();
        }

        Map<String, List<String>> langMap = activePhrases.get(lang);
        if (langMap == null) langMap = activePhrases.get("en");
        if (langMap == null) return null;

        List<String> list = langMap.get(category);
        if (list == null || list.isEmpty()) return null;

        int size = list.size();
        if (size == 1) return list.get(0);

        String cacheKey = lang + "_" + category;
        int next = ThreadLocalRandom.current().nextInt(size);
        Integer last = lastIndexByCategory.get(cacheKey);
        if (last != null && next == last) {
            next = (next + 1) % size;
        }
        lastIndexByCategory.put(cacheKey, next);
        return list.get(next);
    }
}
