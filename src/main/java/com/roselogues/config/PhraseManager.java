package com.roselogues.config;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.logging.LogUtils;
import net.minecraftforge.common.ForgeConfigSpec;
import org.slf4j.Logger;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PhraseManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_PHRASE_LENGTH = 256;
    private static final int MAX_PHRASES_PER_CATEGORY = 64;

    private static final Map<String, Map<String, List<String>>> FALLBACK_PHRASES = Map.of(
            "en", Map.of(
                    "hurt", List.of("Ouch!"),
                    "low_hp", List.of("I need to heal..."),
                    "hunger", List.of("I'm hungry."),
                    "darkness", List.of("It's dark here.")
            ),
            "ru", Map.of(
                    "hurt", List.of("\u0410\u0439!"),
                    "low_hp", List.of("\u041d\u0443\u0436\u043d\u043e \u043f\u043e\u0434\u043b\u0435\u0447\u0438\u0442\u044c\u0441\u044f..."),
                    "hunger", List.of("\u042f \u043f\u0440\u043e\u0433\u043e\u043b\u043e\u0434\u0430\u043b\u0441\u044f."),
                    "darkness", List.of("\u0422\u0435\u043c\u043d\u043e.")
            )
    );

    private static volatile Map<String, Map<String, List<String>>> defaultPhrases = new HashMap<>();
    private static volatile Map<String, Map<String, List<String>>> activePhrases = new HashMap<>();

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

    public static void loadDefaults() {
        try (InputStream is = PhraseManager.class.getResourceAsStream("/assets/roselogues/roselogues.json")) {
            if (is == null) {
                LOGGER.error("Roselogues: could not find /assets/roselogues/roselogues.json, using fallback phrases.");
                defaultPhrases = FALLBACK_PHRASES;
                activePhrases = FALLBACK_PHRASES;
                return;
            }
            InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8);
            Type type = new TypeToken<Map<String, Map<String, List<String>>>>() {}.getType();
            Map<String, Map<String, List<String>>> parsed = new Gson().fromJson(reader, type);
            if (parsed == null || parsed.isEmpty()) {
                LOGGER.error("Roselogues: roselogues.json is empty or invalid, using fallback phrases.");
                defaultPhrases = FALLBACK_PHRASES;
                activePhrases = FALLBACK_PHRASES;
                return;
            }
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
            defaultPhrases = Collections.unmodifiableMap(sanitizedMap);
            activePhrases = defaultPhrases;
        } catch (Exception e) {
            LOGGER.error("Roselogues: failed to parse roselogues.json, using fallback phrases.", e);
            defaultPhrases = FALLBACK_PHRASES;
            activePhrases = FALLBACK_PHRASES;
        }
    }

    public static List<String> getDefaultList(String lang, String category) {
        Map<String, List<String>> langMap = defaultPhrases.get(lang);
        if (langMap == null) return new ArrayList<>();
        List<String> list = langMap.get(category);
        return list != null ? new ArrayList<>(list) : new ArrayList<>();
    }

    public static void syncFromConfig() {
        Map<String, Map<String, List<String>>> next = new HashMap<>();
        next.put("en", readLangMap(RoseloguesConfig.CLIENT.phrasesEn));
        next.put("ru", readLangMap(RoseloguesConfig.CLIENT.phrasesRu));
        activePhrases = Collections.unmodifiableMap(next);
    }

    private static Map<String, List<String>> readLangMap(Map<String, ForgeConfigSpec.ConfigValue<List<? extends String>>> configMap) {
        Map<String, List<String>> result = new HashMap<>();
        for (var entry : configMap.entrySet()) {
            result.put(entry.getKey(), sanitizeList(entry.getValue().get()));
        }
        return Collections.unmodifiableMap(result);
    }

    public static String pickPhrase(String lang, String category, int seedIndex) {
        Map<String, List<String>> langMap = activePhrases.getOrDefault(lang, activePhrases.get("en"));
        if (langMap == null) return null;
        List<String> list = langMap.get(category);
        if (list == null || list.isEmpty()) return null;
        return list.get(Math.floorMod(seedIndex, list.size()));
    }
}
