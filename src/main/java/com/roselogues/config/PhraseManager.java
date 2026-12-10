package com.roselogues.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.roselogues.RoseloguesMod;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class PhraseManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path CONFIG_PATH = FMLPaths.CONFIGDIR.get().resolve("dialogue_phrases.json");
    private static final Type MAP_TYPE = new TypeToken<Map<String, Map<String, List<String>>>>() {}.getType();

    private static Map<String, Map<String, List<String>>> phrases = new HashMap<>();
    private static final Map<String, Integer> lastIndexByCategory = new HashMap<>();

    public static void load() {
        Map<String, Map<String, List<String>>> defaults = loadDefaultsFromJar();
        try {
            if (!Files.exists(CONFIG_PATH)) {
                phrases = defaults;
                if (!phrases.isEmpty()) {
                    save(phrases);
                }
                return;
            }

            try (Reader reader = Files.newBufferedReader(CONFIG_PATH, StandardCharsets.UTF_8)) {
                Map<String, Map<String, List<String>>> loaded = GSON.fromJson(reader, MAP_TYPE);
                if (loaded == null || !loaded.containsKey("en") || !loaded.containsKey("ru")) {
                    phrases = defaults;
                    if (!phrases.isEmpty()) {
                        save(phrases);
                    }
                    return;
                }

                boolean updated = false;
                for (String lang : List.of("en", "ru")) {
                    Map<String, List<String>> defLang = defaults.get(lang);
                    Map<String, List<String>> curLang = loaded.computeIfAbsent(lang, k -> new HashMap<>());
                    if (defLang != null) {
                        for (Map.Entry<String, List<String>> entry : defLang.entrySet()) {
                            if (!curLang.containsKey(entry.getKey()) || curLang.get(entry.getKey()).isEmpty()) {
                                curLang.put(entry.getKey(), entry.getValue());
                                updated = true;
                            }
                        }
                    }
                }

                phrases = loaded;
                if (updated && !phrases.isEmpty()) {
                    save(phrases);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
            phrases = defaults;
        }
    }

    private static Map<String, Map<String, List<String>>> loadDefaultsFromJar() {
        try {
            var modFileInfo = ModList.get().getModFileById(RoseloguesMod.MOD_ID);
            if (modFileInfo != null) {
                Path resourcePath = modFileInfo.getFile().findResource("assets", RoseloguesMod.MOD_ID, "default_phrases.json");
                if (Files.exists(resourcePath)) {
                    try (Reader reader = Files.newBufferedReader(resourcePath, StandardCharsets.UTF_8)) {
                        Map<String, Map<String, List<String>>> parsed = GSON.fromJson(reader, MAP_TYPE);
                        if (parsed != null) return parsed;
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return new HashMap<>();
    }

    private static void save(Map<String, Map<String, List<String>>> data) {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH, StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static String pickPhrase(String lang, String category) {
        Map<String, List<String>> langMap = phrases.get(lang);
        if (langMap == null) langMap = phrases.get("en");
        if (langMap == null) return null;

        List<String> list = langMap.get(category);
        if (list == null || list.isEmpty()) return null;

        int size = list.size();
        if (size == 1) return list.get(0);

        int next = ThreadLocalRandom.current().nextInt(size);
        Integer last = lastIndexByCategory.get(category);
        if (last != null && next == last) {
            next = (next + 1) % size;
        }
        lastIndexByCategory.put(category, next);
        return list.get(next);
    }
}
