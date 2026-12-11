package com.roselogues.client;

import com.roselogues.RoseloguesMod;
import com.roselogues.config.PhraseManager;
import com.roselogues.config.RoseloguesConfig;
import com.roselogues.network.ClientSayPacket;
import com.roselogues.network.ClientVoiceSyncPacket;
import com.roselogues.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@Mod.EventBusSubscriber(modid = RoseloguesMod.MOD_ID, value = Dist.CLIENT)
public class ClientDialogueHandler {

    private static final boolean TEXT_ANIMATOR_LOADED = ModList.get().isLoaded("textanimator");
    private static boolean taChecked = false;
    private static Class<?> taParamsInterface = null;
    private static Object taEmptyParams = null;
    private static Method taStyleAddEffectMethod = null;
    private static Method taStyleGetEffectsMethod = null;
    private static final Map<String, Object> taEffectCache = new ConcurrentHashMap<>();

    private static void ensureTextAnimator() {
        if (taChecked || !TEXT_ANIMATOR_LOADED) return;
        taChecked = true;
        try {
            Class<?> effectClass = Class.forName("snownee.textanimator.effect.Effect");
            taParamsInterface = Class.forName("snownee.textanimator.effect.params.Params");
            Class<?> emptyParamsClass = Class.forName("snownee.textanimator.effect.params.EmptyParams");

            for (Field f : emptyParamsClass.getFields()) {
                if (taParamsInterface.isAssignableFrom(f.getType())) {
                    taEmptyParams = f.get(null);
                    break;
                }
            }
            if (taEmptyParams == null) {
                Constructor<?> ctor = emptyParamsClass.getConstructor();
                taEmptyParams = ctor.newInstance();
            }

            Class<?> taStyleClass = Class.forName("snownee.textanimator.duck.TAStyle");
            for (Method m : taStyleClass.getMethods()) {
                if (m.getParameterCount() == 1 && m.getParameterTypes()[0].isAssignableFrom(effectClass)) {
                    taStyleAddEffectMethod = m;
                } else if (m.getParameterCount() == 0 && List.class.isAssignableFrom(m.getReturnType())) {
                    taStyleGetEffectsMethod = m;
                }
            }
        } catch (Exception ignored) {}
    }

    private static Object getCachedTaEffect(String className) {
        if (className == null || className.isEmpty()) return null;
        ensureTextAnimator();
        if (taParamsInterface == null || taEmptyParams == null) return null;
        return taEffectCache.computeIfAbsent(className, name -> {
            try {
                Class<?> cls = Class.forName("snownee.textanimator.effect." + name);
                for (Constructor<?> ctor : cls.getConstructors()) {
                    if (ctor.getParameterCount() == 1 && ctor.getParameterTypes()[0].isAssignableFrom(taParamsInterface)) {
                        return ctor.newInstance(taEmptyParams);
                    }
                    if (ctor.getParameterCount() == 0) {
                        return ctor.newInstance();
                    }
                }
            } catch (Exception ignored) {}
            return null;
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Style applyTextAnimatorEffect(Style baseStyle, String className) {
        Object effect = getCachedTaEffect(className);
        if (effect == null) return baseStyle;
        Style copy = baseStyle.withItalic(baseStyle.isItalic());
        try {
            if (taStyleAddEffectMethod != null) {
                taStyleAddEffectMethod.invoke(copy, effect);
                return copy;
            }
            if (taStyleGetEffectsMethod != null) {
                List list = (List) taStyleGetEffectsMethod.invoke(copy);
                if (list != null) {
                    list.add(effect);
                    return copy;
                }
            }
        } catch (Exception ignored) {}
        return baseStyle;
    }
    private record VoiceProfile(SoundEvent sound, float basePitch) {}

    private static class ActiveDialogue {
        private static final long FADE_OUT_MS = 500L;

        final int priority;
        final String text;
        final String inlineClassName;
        final long startTimeMs;
        final long charDelayMs;
        final long stayDurationMs;
        int lastRenderedChars = 0;
        String lastRenderedSlice = "";
        Component cachedComponent = null;
        List<FormattedCharSequence> cachedLines = List.of();
        int currentAlpha = 255;

        ActiveDialogue(int priority, String rawText, int typingSpeedTicks, int stayDurationTicks) {
            this.priority = priority;
            String parsedClass = "";
            String cleaned = rawText;
            if (TEXT_ANIMATOR_LOADED && rawText.startsWith("<")) {
                int close = rawText.indexOf('>');
                if (close > 1 && close <= 20 && !rawText.startsWith("</")) {
                    String rawTag = rawText.substring(1, close).trim();
                    parsedClass = RoseloguesConfig.TextAnimationType.classNameFromTag(rawTag);
                    if (!parsedClass.isEmpty()) {
                        cleaned = rawText.replaceAll("</?" + rawTag + ">", "");
                    }
                }
            }
            this.inlineClassName = parsedClass;
            this.text = cleaned;
            this.startTimeMs = System.currentTimeMillis();
            this.charDelayMs = Math.max(1, typingSpeedTicks) * 50L;
            this.stayDurationMs = Math.max(1, stayDurationTicks) * 50L;
        }

        private Component buildAnimatedComponent(String slice) {
            if (TEXT_ANIMATOR_LOADED) {
                String clsName = inlineClassName;
                if (clsName.isEmpty()) {
                    RoseloguesConfig.TextAnimationType anim = RoseloguesConfig.CLIENT.textAnimation.get();
                    if (anim != null) clsName = anim.className;
                }
                if (!clsName.isEmpty()) {
                    Style animated = applyTextAnimatorEffect(Style.EMPTY, clsName);
                    return Component.literal(slice).withStyle(animated);
                }
            }
            return Component.literal(slice);
        }

        boolean updateSlice(long now) {
            long elapsed = now - startTimeMs;
            int targetSteps = (int) (elapsed / charDelayMs) + 1;

            int idx = 0;
            int steps = 0;
            int len = text.length();
            while (idx < len && steps < targetSteps) {
                if (text.charAt(idx) == '§' && idx + 1 < len) {
                    idx += 2;
                    continue;
                }
                idx += Character.charCount(text.codePointAt(idx));
                steps++;
            }

            if (idx >= len) {
                long typingTotalMs = steps * charDelayMs;
                long totalDurationMs = typingTotalMs + stayDurationMs;
                if (elapsed > totalDurationMs) {
                    return false;
                }
                long remainingMs = totalDurationMs - elapsed;
                if (remainingMs < FADE_OUT_MS) {
                    currentAlpha = Math.max(5, (int) ((remainingMs * 255L) / FADE_OUT_MS));
                } else {
                    currentAlpha = 255;
                }
            } else {
                currentAlpha = 255;
            }

            if (idx != lastRenderedChars) {
                lastRenderedChars = idx;
                lastRenderedSlice = text.substring(0, idx);
                cachedComponent = buildAnimatedComponent(lastRenderedSlice);
                cachedLines = null;
            }
            return true;
        }
    }

    private static final List<VoiceProfile> VOICE_PROFILES = List.of(
            new VoiceProfile(SoundEvents.NOTE_BLOCK_HARP.get(), 0.72f),
            new VoiceProfile(SoundEvents.NOTE_BLOCK_FLUTE.get(), 0.65f),
            new VoiceProfile(SoundEvents.NOTE_BLOCK_GUITAR.get(), 0.78f),
            new VoiceProfile(SoundEvents.NOTE_BLOCK_XYLOPHONE.get(), 0.62f),
            new VoiceProfile(SoundEvents.NOTE_BLOCK_BANJO.get(), 0.70f),
            new VoiceProfile(SoundEvents.NOTE_BLOCK_BASS.get(), 0.82f)
    );
    private static final Map<String, VoiceProfile> NAMED_VOICES = Map.of(
            "harp", VOICE_PROFILES.get(0),
            "flute", VOICE_PROFILES.get(1),
            "guitar", VOICE_PROFILES.get(2),
            "xylophone", VOICE_PROFILES.get(3),
            "banjo", VOICE_PROFILES.get(4),
            "bass", VOICE_PROFILES.get(5)
    );

    private static final Map<String, Integer> PRIORITIES = Map.ofEntries(
            Map.entry("idle_chat", 1),
            Map.entry("weather_rain", 1), Map.entry("weather_thunder", 1), Map.entry("darkness", 1),
            Map.entry("hunger", 1), Map.entry("thirst", 1),
            Map.entry("reply_hurt", 2), Map.entry("reply_rare_ore", 2), Map.entry("vial_miss", 2),
            Map.entry("handover_give", 2), Map.entry("reply_handover", 2),
            Map.entry("warm_up", 2), Map.entry("cool_down", 2), Map.entry("eat", 2),
            Map.entry("drink", 2), Map.entry("hand", 2), Map.entry("fishing", 2),
            Map.entry("loot_chest", 2), Map.entry("tame", 2), Map.entry("rare_ore", 2),
            Map.entry("friendly_fire_attack", 3), Map.entry("friendly_fire_hurt", 3),
            Map.entry("reply_help", 3), Map.entry("reply_raid_start", 3), Map.entry("reply_raid_victory", 3),
            Map.entry("reply_low_hp", 3), Map.entry("reply_boss_kill", 3), Map.entry("reply_totem", 3),
            Map.entry("stuck", 3), Map.entry("eat_bad", 3), Map.entry("freeze", 3),
            Map.entry("heat", 3), Map.entry("poison", 3), Map.entry("dimension_nether", 3),
            Map.entry("dimension_end", 3), Map.entry("attack", 3), Map.entry("sniper_hit", 3),
            Map.entry("fall", 3),
            Map.entry("raid_start", 4), Map.entry("raid_victory", 4), Map.entry("raid_defeat", 4),
            Map.entry("ally_death", 4), Map.entry("ally_kill", 4), Map.entry("vial_revive", 4),
            Map.entry("victory", 4), Map.entry("boss_kill", 4), Map.entry("warden_darkness", 4),
            Map.entry("item_broken", 4), Map.entry("magic", 4), Map.entry("explosion", 4),
            Map.entry("fire", 4), Map.entry("drown", 4), Map.entry("hurt", 4),
            Map.entry("call_help", 5), Map.entry("low_hp", 5),
            Map.entry("totem_used", 6), Map.entry("totem_last", 6)
    );
    private static final ScheduledExecutorService ENV_SCHEDULER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "Roselogues-EnvScanner");
        t.setDaemon(true);
        return t;
    });
    private static ScheduledFuture<?> envTask = null;

    private static ActiveDialogue ownDialogue = null;
    private static final Map<UUID, ActiveDialogue> worldDialogues = new HashMap<>();
    private static long cooldownUntil = 0;
    private static long handBlockUntil = 0;

    private static final Map<String, Long> clientTriggerCooldowns = new HashMap<>();
    private static final Map<UUID, VoiceProfile> voiceCache = new HashMap<>();

    private static int lastThirst = -1;
    private static boolean wasCold = false;
    private static boolean wasHot = false;

    private static boolean hooksInitialized = false;
    private static Method csGetTempMethod = null;
    private static Object csTraitBody = null;
    private static Capability<?> thirstCap = null;
    private static Method getThirstMethod = null;

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void initModHooks() {
        if (hooksInitialized) return;
        hooksInitialized = true;

        if (ModList.get().isLoaded("cold_sweat")) {
            try {
                Class<?> tempClass = Class.forName("com.momosoftworks.coldsweat.api.util.Temperature");
                Class<?> traitClass = Class.forName("com.momosoftworks.coldsweat.api.util.Temperature$Trait");
                csTraitBody = Enum.valueOf((Class<Enum>) traitClass, "BODY");
                csGetTempMethod = tempClass.getMethod("get", LivingEntity.class, traitClass);
            } catch (Exception ignored) {}
        }

        if (ModList.get().isLoaded("thirst")) {
            try {
                Class<?> modCaps = Class.forName("cn.mlus.thirst.foundation.common.capability.ModCapabilities");
                Field f = modCaps.getField("PLAYER_THIRST");
                thirstCap = (Capability<?>) f.get(null);
            } catch (Exception ignored) {}
        }
    }

    private static double getBodyTemperature(Player player) {
        if (csGetTempMethod != null && csTraitBody != null) {
            try {
                Object res = csGetTempMethod.invoke(null, player, csTraitBody);
                if (res instanceof Number num) return num.doubleValue();
            } catch (Exception ignored) {}
        }
        return 0.0;
    }

    private static int getPlayerThirst(Player player) {
        if (thirstCap != null) {
            try {
                Optional<?> opt = player.getCapability(thirstCap).resolve();
                if (opt.isPresent()) {
                    Object capObj = opt.get();
                    if (getThirstMethod == null) {
                        getThirstMethod = capObj.getClass().getMethod("getThirst");
                    }
                    Object val = getThirstMethod.invoke(capObj);
                    if (val instanceof Number num) return num.intValue();
                }
            } catch (Exception ignored) {}
        }
        return -1;
    }

    private static boolean isDialogueEnabled(Minecraft mc) {
        if (mc.level == null) return false;
        return mc.isLocalServer()
                ? RoseloguesConfig.CLIENT.enableInSingleplayer.get()
                : RoseloguesConfig.CLIENT.enableInMultiplayer.get();
    }

    public static boolean hasWorldDialogues() {
        return !worldDialogues.isEmpty();
    }

    public static Component getOwnVisibleComponent() {
        if (ownDialogue == null) return null;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !player.isAlive() || player.isDeadOrDying() || player.isUnderWater()) {
            ownDialogue = null;
            return null;
        }
        if (!ownDialogue.updateSlice(System.currentTimeMillis())) {
            ownDialogue = null;
            cooldownUntil = System.currentTimeMillis() + 5000L;
            return null;
        }
        return ownDialogue.lastRenderedSlice.isEmpty() ? null : ownDialogue.cachedComponent;
    }

    public static int getOwnAlpha() {
        return ownDialogue != null ? ownDialogue.currentAlpha : 255;
    }

    public static List<FormattedCharSequence> getCachedWorldLines(UUID playerUuid, Minecraft mc) {
        ActiveDialogue d = worldDialogues.get(playerUuid);
        if (d == null) return null;
        if (!d.updateSlice(System.currentTimeMillis())) {
            worldDialogues.remove(playerUuid);
            return null;
        }
        if (d.lastRenderedSlice.isEmpty() || d.cachedComponent == null) return null;
        if (d.cachedLines == null) {
            d.cachedLines = mc.font.split(d.cachedComponent, 140);
        }
        return d.cachedLines;
    }

    public static int getWorldAlpha(UUID playerUuid) {
        ActiveDialogue d = worldDialogues.get(playerUuid);
        return d != null ? d.currentAlpha : 255;
    }

    public static void syncVoiceToServer() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.getConnection() != null) {
            String type = RoseloguesConfig.CLIENT.voiceType.get().name().toLowerCase(Locale.ROOT);
            float pitch = RoseloguesConfig.CLIENT.voicePitch.get().floatValue();
            ModNetwork.sendToServer(new ClientVoiceSyncPacket(type, pitch));
        }
    }

    @SubscribeEvent
    public static void onClientLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        lastThirst = -1;
        wasCold = false;
        wasHot = false;
        ownDialogue = null;
        worldDialogues.clear();
        voiceCache.clear();
        clientTriggerCooldowns.clear();
        WorldDialogueRenderer.clearCache();
        syncVoiceToServer();

        if (envTask != null) envTask.cancel(false);
        envTask = ENV_SCHEDULER.scheduleAtFixedRate(
                () -> Minecraft.getInstance().execute(ClientDialogueHandler::scanEnvironment),
                2500L, 2500L, TimeUnit.MILLISECONDS
        );
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (envTask != null) {
            envTask.cancel(false);
            envTask = null;
        }
        ownDialogue = null;
        worldDialogues.clear();
        voiceCache.clear();
        clientTriggerCooldowns.clear();
        WorldDialogueRenderer.clearCache();
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof Player player) {
            UUID uuid = player.getUUID();
            worldDialogues.remove(uuid);
            voiceCache.remove(uuid);
        }
    }

    @SubscribeEvent
    public static void onClientRespawn(ClientPlayerNetworkEvent.Clone event) {
        lastThirst = -1;
        wasCold = false;
        wasHot = false;
        ownDialogue = null;
    }
    private static VoiceProfile resolveVoice(UUID speakerUuid, String syncedType, float syncedPitch) {
        String chosen = syncedType != null ? syncedType.toLowerCase(Locale.ROOT).trim() : "auto";
        float customPitch = syncedPitch;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getUUID().equals(speakerUuid)) {
            chosen = RoseloguesConfig.CLIENT.voiceType.get().name().toLowerCase(Locale.ROOT);
            customPitch = RoseloguesConfig.CLIENT.voicePitch.get().floatValue();
        }

        if (Float.isNaN(customPitch) || Float.isInfinite(customPitch)) {
            customPitch = 0.0f;
        } else if (customPitch > 0.0f) {
            customPitch = Math.max(0.5f, Math.min(1.5f, customPitch));
        }

        VoiceProfile custom = NAMED_VOICES.get(chosen);
        if (custom != null) {
            return customPitch > 0.0f ? new VoiceProfile(custom.sound(), customPitch) : custom;
        }
        VoiceProfile auto = voiceCache.computeIfAbsent(speakerUuid, u -> VOICE_PROFILES.get(Math.floorMod(u.hashCode(), VOICE_PROFILES.size())));
        return customPitch > 0.0f ? new VoiceProfile(auto.sound(), customPitch) : auto;
    }

    public static SoundEvent getPreviewSound(UUID uuid, String type) {
        String chosen = type != null ? type.toLowerCase(Locale.ROOT).trim() : "auto";
        VoiceProfile custom = NAMED_VOICES.get(chosen);
        if (custom != null) return custom.sound();
        return voiceCache.computeIfAbsent(uuid, u -> VOICE_PROFILES.get(Math.floorMod(u.hashCode(), VOICE_PROFILES.size()))).sound();
    }

    public static float getPreviewDefaultPitch(UUID uuid, String type) {
        String chosen = type != null ? type.toLowerCase(Locale.ROOT).trim() : "auto";
        VoiceProfile custom = NAMED_VOICES.get(chosen);
        if (custom != null) return custom.basePitch();
        return voiceCache.computeIfAbsent(uuid, u -> VOICE_PROFILES.get(Math.floorMod(u.hashCode(), VOICE_PROFILES.size()))).basePitch();
    }

    private static boolean canClientTrigger(String key) {
        long cooldownMs = RoseloguesConfig.COMMON.getCooldownMs(key);
        if (cooldownMs <= 0) return true;
        long now = System.currentTimeMillis();
        Long until = clientTriggerCooldowns.get(key);
        if (until == null || now >= until) {
            clientTriggerCooldowns.put(key, now + cooldownMs);
            return true;
        }
        return false;
    }

    private static void say(String category) {
        Minecraft mc = Minecraft.getInstance();
        if (!isDialogueEnabled(mc) || mc.player == null || !mc.player.isAlive() || mc.player.isDeadOrDying() || mc.player.isUnderWater()) return;

        int p = PRIORITIES.getOrDefault(category, 1);
        if ((ownDialogue != null && ownDialogue.priority >= p) || (ownDialogue == null && 5 > p && cooldownUntil > System.currentTimeMillis())) {
            return;
        }
        ModNetwork.sendToServer(new ClientSayPacket(category));
        cooldownUntil = System.currentTimeMillis() + 5000L;
    }
    private static void scheduleVoiceSounds(Minecraft mc, Player speaker, VoiceProfile voice, String text, int typingSpeed, int everyN, float vol) {
        if (vol <= 0.0f || speaker == null) return;
        SoundManager soundManager = mc.getSoundManager();
        RandomSource random = RandomSource.create();

        int idx = 0;
        int len = text.length();
        int step = 0;
        int spoken = 0;

        while (idx < len) {
            if (text.charAt(idx) == '§' && idx + 1 < len) {
                idx += 2;
                continue;
            }
            int cp = text.codePointAt(idx);
            idx += Character.charCount(cp);
            if (cp != ' ' && cp != '.' && cp != ',' && cp != '!' && cp != '?' && cp != '-') {
                spoken++;
                if (spoken % everyN == 1) {
                    float pitch = voice.basePitch() + ThreadLocalRandom.current().nextFloat() * 0.12f;
                    soundManager.playDelayed(
                            new EntityBoundSoundInstance(voice.sound(), SoundSource.PLAYERS, vol, pitch, speaker, random.nextLong()),
                            step * typingSpeed
                    );
                }
            }
            step++;
        }
    }

    public static void onBroadcastReceived(String category, UUID speakerUuid, String voiceType, float voicePitch, int phraseIndex) {
        if (category == null || speakerUuid == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (!isDialogueEnabled(mc) || mc.player == null) return;

        boolean isSelf = mc.player.getUUID().equals(speakerUuid);
        Player speaker = isSelf ? mc.player : (mc.level != null ? mc.level.getPlayerByUUID(speakerUuid) : null);
        boolean isTotem = "totem_used".equals(category) || "totem_last".equals(category);
        if (speaker == null || speaker.isUnderWater() || (!isTotem && (!speaker.isAlive() || speaker.isDeadOrDying()))) return;

        int p = PRIORITIES.getOrDefault(category, 1);
        ActiveDialogue existing = isSelf ? ownDialogue : worldDialogues.get(speakerUuid);
        if (existing != null && (p >= 5 ? existing.priority > p : existing.priority >= p)) {
            return;
        }

        RoseloguesConfig.LanguageMode mode = RoseloguesConfig.CLIENT.languageMode.get();
        String lang;
        if (mode == RoseloguesConfig.LanguageMode.RU) {
            lang = "ru";
        } else if (mode == RoseloguesConfig.LanguageMode.EN) {
            lang = "en";
        } else {
            String langCode = mc.getLanguageManager().getSelected();
            lang = (langCode != null && langCode.equalsIgnoreCase("ru_ru")) ? "ru" : "en";
        }

        String phrase = PhraseManager.pickPhrase(lang, category, phraseIndex);
        if ((phrase == null || phrase.isEmpty()) && "totem_last".equals(category)) {
            phrase = PhraseManager.pickPhrase(lang, "totem_used", phraseIndex);
        }
        if (phrase == null || phrase.isEmpty()) return;

        int typingSpeed = RoseloguesConfig.CLIENT.typingSpeedTicks.get();
        int stayTicks = RoseloguesConfig.CLIENT.stayDurationTicks.get();
        int everyN = RoseloguesConfig.CLIENT.soundEveryNChars.get();
        float vol = RoseloguesConfig.CLIENT.voiceVolume.get().floatValue();

        VoiceProfile profile = resolveVoice(speakerUuid, voiceType, voicePitch);
        ActiveDialogue next = new ActiveDialogue(p, phrase, typingSpeed, stayTicks);

        if (isSelf) {
            ownDialogue = next;
        } else {
            worldDialogues.put(speakerUuid, next);
        }
        scheduleVoiceSounds(mc, speaker, profile, phrase, typingSpeed, everyN, vol);
    }

    @SubscribeEvent
    public static void onRightClickEmpty(PlayerInteractEvent.RightClickEmpty event) {
        checkHandDrink(event.getEntity());
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        checkHandDrink(event.getEntity());
    }

    private static void checkHandDrink(Player player) {
        if (!(player instanceof LocalPlayer local) || !local.isCrouching()) return;
        if (!local.getMainHandItem().isEmpty() || !local.getOffhandItem().isEmpty()) return;
        if (local.isCreative() || local.isSpectator() || !local.isAlive()) return;

        initModHooks();
        int curThirst = getPlayerThirst(local);
        if (curThirst >= 0 && 20 > curThirst) {
            Vec3 eyePos = local.getEyePosition(1.0f);
            Vec3 endPos = eyePos.add(local.getViewVector(1.0f).scale(5.0));
            BlockHitResult hit = local.level().clip(new ClipContext(eyePos, endPos, ClipContext.Block.OUTLINE, ClipContext.Fluid.SOURCE_ONLY, local));
            if (hit.getType() == HitResult.Type.BLOCK && local.level().getBlockState(hit.getBlockPos()).is(Blocks.WATER)) {
                handBlockUntil = System.currentTimeMillis() + 3000L;
                if (canClientTrigger("hand")) say("hand");
            }
        }
    }

    @SubscribeEvent
    public static void onEffectAdded(MobEffectEvent.Added event) {
        if (!(event.getEntity() instanceof LocalPlayer player) || player.isCreative() || player.isSpectator() || !player.isAlive()) return;
        MobEffect effect = event.getEffectInstance().getEffect();
        if (effect == MobEffects.DARKNESS && canClientTrigger("warden_darkness")) {
            say("warden_darkness");
        } else if ((effect == MobEffects.POISON || effect == MobEffects.WITHER) && canClientTrigger("poison")) {
            say("poison");
        }
    }

    private static void scanEnvironment() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || !isDialogueEnabled(mc)) return;
        if (!player.isAlive() || player.isDeadOrDying() || player.isCreative() || player.isSpectator() || player.isUnderWater()) return;

        initModHooks();

        if (player.getHealth() > 0) {
            int curT = getPlayerThirst(player);
            if (curT >= 0) {
                if (lastThirst != -1 && curT > lastThirst && System.currentTimeMillis() > handBlockUntil) {
                    if (canClientTrigger("drink")) say("drink");
                } else if (6 >= curT && canClientTrigger("thirst")) {
                    say("thirst");
                }
                lastThirst = curT;
            }
        } else {
            lastThirst = -1;
        }

        double temp = getBodyTemperature(player);
        boolean inHotEnv = player.isOnFire() || player.isInLava() || mc.level.dimension().equals(Level.NETHER);
        boolean isColdNow = !inHotEnv && (player.getTicksFrozen() >= 60 || temp <= -50.0);
        boolean isHotNow = (temp >= 50.0);

        if (isColdNow) {
            wasCold = true;
            wasHot = false;
        } else if (wasCold && temp >= -15.0 && temp <= 15.0 && player.getTicksFrozen() == 0) {
            wasCold = false;
            if (canClientTrigger("warm_up")) say("warm_up");
        }

        if (isHotNow) {
            wasHot = true;
            wasCold = false;
        } else if (wasHot && temp <= 15.0 && temp >= -15.0) {
            wasHot = false;
            if (canClientTrigger("cool_down")) say("cool_down");
        }

        BlockPos pos = player.blockPosition();
        BlockState state = mc.level.getBlockState(pos);
        boolean isStuck = state.is(Blocks.COBWEB) || state.is(Blocks.SWEET_BERRY_BUSH);

        if (isColdNow && canClientTrigger("freeze")) {
            say("freeze");
        } else if (isHotNow && canClientTrigger("heat")) {
            say("heat");
        } else if (isStuck && canClientTrigger("stuck")) {
            say("stuck");
        } else if (6 >= player.getFoodData().getFoodLevel() && canClientTrigger("hunger")) {
            say("hunger");
        } else if (!mc.level.dimensionType().hasCeiling()
                && !mc.level.dimensionType().hasFixedTime()
                && !player.hasEffect(MobEffects.NIGHT_VISION)) {
            int blockLight = mc.level.getBrightness(LightLayer.BLOCK, pos);
            int skyLight = mc.level.getBrightness(LightLayer.SKY, pos);
            long timeOfDay = mc.level.getDayTime() % 24000L;
            boolean isRealNight = (timeOfDay >= 13000L && 23000L >= timeOfDay);
            boolean isDark = (2 >= blockLight) && (skyLight == 0 || isRealNight);

            if (isDark && canClientTrigger("darkness")) {
                say("darkness");
            }
        }
    }
}
