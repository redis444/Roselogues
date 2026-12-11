package com.roselogues.client;

import com.roselogues.RoseloguesMod;
import com.roselogues.config.PhraseManager;
import com.roselogues.config.RoseloguesConfig;
import com.roselogues.network.ClientSayPacket;
import com.roselogues.network.ClientVoiceSyncPacket;
import com.roselogues.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Mod.EventBusSubscriber(modid = RoseloguesMod.MOD_ID, value = Dist.CLIENT)
public class ClientDialogueHandler {

    private record VoiceProfile(SoundEvent sound, float basePitch) {}

    private static class ActiveDialogue {
        final UUID speakerUuid;
        final VoiceProfile voice;
        final int priority;
        final String text;
        List<FormattedCharSequence> cachedLines = List.of();
        int charIndex = 0;
        int spokenChars = 0;
        int ticks = 0;
        int finishTick = -1;

        ActiveDialogue(UUID speakerUuid, VoiceProfile voice, int priority, String text) {
            this.speakerUuid = speakerUuid;
            this.voice = voice;
            this.priority = priority;
            this.text = text;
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
            Map.entry("weather_rain", 1), Map.entry("weather_thunder", 1), Map.entry("darkness", 1),
            Map.entry("hunger", 1), Map.entry("thirst", 1),
            Map.entry("warm_up", 2), Map.entry("cool_down", 2), Map.entry("eat", 2),
            Map.entry("drink", 2), Map.entry("hand", 2), Map.entry("fishing", 2),
            Map.entry("loot_chest", 2), Map.entry("tame", 2), Map.entry("rare_ore", 2),
            Map.entry("stuck", 3), Map.entry("eat_bad", 3), Map.entry("freeze", 3),
            Map.entry("heat", 3), Map.entry("poison", 3), Map.entry("dimension_nether", 3),
            Map.entry("dimension_end", 3), Map.entry("attack", 3), Map.entry("sniper_hit", 3),
            Map.entry("fall", 3),
            Map.entry("victory", 4), Map.entry("boss_kill", 4), Map.entry("warden_darkness", 4),
            Map.entry("item_broken", 4), Map.entry("magic", 4), Map.entry("explosion", 4),
            Map.entry("fire", 4), Map.entry("drown", 4), Map.entry("hurt", 4),
            Map.entry("low_hp", 5),
            Map.entry("totem_used", 6), Map.entry("totem_last", 6)
    );

    private static ActiveDialogue ownDialogue = null;
    private static final Map<UUID, ActiveDialogue> worldDialogues = new HashMap<>();
    private static boolean wasRightClickDown = false;
    private static long cooldownUntil = 0;
    private static long handBlockUntil = 0;

    private static final Map<String, Long> clientTriggerCooldowns = new HashMap<>();
    private static final Map<UUID, VoiceProfile> voiceCache = new HashMap<>();

    private static int lastThirst = -1;
    private static boolean wasCold = false;
    private static boolean wasHot = false;

    private static boolean hooksInitialized = false;
    private static Method csGetTempMethod = null;
    private static Object csTraitCore = null;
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
                csTraitCore = Enum.valueOf((Class<Enum>) traitClass, "CORE");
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
        if (csGetTempMethod != null && csTraitCore != null) {
            try {
                Object res = csGetTempMethod.invoke(null, player, csTraitCore);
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

    public static List<FormattedCharSequence> getCachedWorldLines(UUID playerUuid) {
        ActiveDialogue d = worldDialogues.get(playerUuid);
        return (d != null && d.charIndex > 0) ? d.cachedLines : null;
    }

    public static void syncVoiceToServer() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.getConnection() != null) {
            String type = RoseloguesConfig.CLIENT.voiceType.get();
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
        syncVoiceToServer();
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ownDialogue = null;
        worldDialogues.clear();
        voiceCache.clear();
        clientTriggerCooldowns.clear();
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
    }

    private static VoiceProfile resolveVoice(UUID speakerUuid, String syncedType, float syncedPitch) {
        String chosen = syncedType != null ? syncedType.toLowerCase(Locale.ROOT).trim() : "auto";
        float customPitch = syncedPitch;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getUUID().equals(speakerUuid)) {
            chosen = RoseloguesConfig.CLIENT.voiceType.get().toLowerCase(Locale.ROOT).trim();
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
        if (!isDialogueEnabled(mc) || mc.player == null || mc.player.isUnderWater()) return;

        int p = PRIORITIES.getOrDefault(category, 1);
        if ((ownDialogue != null && ownDialogue.priority >= p) || (ownDialogue == null && 5 > p && cooldownUntil > System.currentTimeMillis())) {
            return;
        }
        ModNetwork.sendToServer(new ClientSayPacket(category));
        cooldownUntil = System.currentTimeMillis() + 5000L;
    }

    public static void onBroadcastReceived(String category, UUID speakerUuid, String voiceType, float voicePitch, int phraseIndex) {
        if (category == null || speakerUuid == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (!isDialogueEnabled(mc) || mc.player == null) return;

        boolean isSelf = mc.player.getUUID().equals(speakerUuid);
        if (mc.level != null) {
            Player speaker = mc.level.getPlayerByUUID(speakerUuid);
            if (speaker != null && speaker.isUnderWater()) return;
        }

        int p = PRIORITIES.getOrDefault(category, 1);
        ActiveDialogue existing = isSelf ? ownDialogue : worldDialogues.get(speakerUuid);
        if (existing != null && (p >= 5 ? existing.priority > p : existing.priority >= p)) {
            return;
        }

        String mode = RoseloguesConfig.CLIENT.languageMode.get();
        String lang;
        if ("ru".equalsIgnoreCase(mode)) {
            lang = "ru";
        } else if ("en".equalsIgnoreCase(mode)) {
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

        ActiveDialogue next = new ActiveDialogue(speakerUuid, resolveVoice(speakerUuid, voiceType, voicePitch), p, phrase);
        if (isSelf) {
            ownDialogue = next;
        } else {
            worldDialogues.put(speakerUuid, next);
        }
    }

    private static boolean tickDialogue(ActiveDialogue d, Minecraft mc, LocalPlayer localPlayer, boolean isSelf) {
        d.ticks++;
        String text = d.text;
        int typingSpeed = RoseloguesConfig.CLIENT.typingSpeedTicks.get();

        if (text.length() > d.charIndex) {
            if (d.ticks % typingSpeed == 0) {
                while (text.length() > d.charIndex && text.charAt(d.charIndex) == '§') {
                    d.charIndex += 2;
                }
                if (text.length() > d.charIndex) {
                    int cp = text.codePointAt(d.charIndex);
                    d.charIndex += Character.charCount(cp);

                    if (isSelf) {
                        localPlayer.displayClientMessage(Component.literal(text.substring(0, d.charIndex)), true);
                    } else {
                        d.cachedLines = mc.font.split(Component.literal(text.substring(0, d.charIndex)), 140);
                    }

                    if (cp != ' ' && cp != '.' && cp != ',' && cp != '!' && cp != '?' && cp != '-') {
                        d.spokenChars++;
                        int everyN = RoseloguesConfig.CLIENT.soundEveryNChars.get();
                        float vol = RoseloguesConfig.CLIENT.voiceVolume.get().floatValue();
                        if (vol > 0.0f && d.spokenChars % everyN == 1) {
                            Player speaker = isSelf ? localPlayer : mc.level.getPlayerByUUID(d.speakerUuid);
                            if (speaker != null) {
                                float pitch = d.voice.basePitch + ThreadLocalRandom.current().nextFloat() * 0.12f;
                                mc.level.playLocalSound(speaker.getX(), speaker.getY(), speaker.getZ(), d.voice.sound, SoundSource.PLAYERS, vol, pitch, false);
                            }
                        }
                    }
                }
            }
            if (d.charIndex >= text.length()) {
                d.finishTick = d.ticks;
            }
            return true;
        } else {
            int stayTicks = RoseloguesConfig.CLIENT.stayDurationTicks.get();
            return d.finishTick == -1 || d.ticks - d.finishTick <= stayTicks;
        }
    }
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (!isDialogueEnabled(mc)) {
            ownDialogue = null;
            worldDialogues.clear();
            return;
        }

        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) return;

        initModHooks();

        if (player.isUnderWater()) {
            ownDialogue = null;
            wasRightClickDown = mc.options.keyUse.isDown();
        } else {
            boolean rDown = mc.options.keyUse.isDown();
            if (rDown && !wasRightClickDown && player.isCrouching()
                    && player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty()
                    && !player.isCreative() && !player.isSpectator()) {
                int curThirst = getPlayerThirst(player);
                if (curThirst >= 0 && 20 > curThirst) {
                    Vec3 eyePos = player.getEyePosition(1.0f);
                    Vec3 lookVec = player.getViewVector(1.0f);
                    Vec3 endPos = eyePos.add(lookVec.scale(5.0));
                    BlockHitResult hit = mc.level.clip(new ClipContext(eyePos, endPos, ClipContext.Block.OUTLINE, ClipContext.Fluid.SOURCE_ONLY, player));
                    if (hit.getType() == HitResult.Type.BLOCK && mc.level.getBlockState(hit.getBlockPos()).is(Blocks.WATER)) {
                        handBlockUntil = System.currentTimeMillis() + 3000L;
                        if (canClientTrigger("hand")) say("hand");
                    }
                }
            }
            wasRightClickDown = rDown;

            if (player.tickCount % 40 == 0 && !player.isCreative() && !player.isSpectator()) {
                if (player.isAlive() && player.getHealth() > 0) {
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
                boolean isColdNow = (player.getTicksFrozen() >= 60 || -50.0 >= temp);
                boolean isHotNow = (temp >= 50.0);

                if (isColdNow) {
                    wasCold = true;
                    wasHot = false;
                } else if (wasCold && temp >= -15.0 && 15.0 >= temp && player.getTicksFrozen() == 0) {
                    wasCold = false;
                    if (canClientTrigger("warm_up")) say("warm_up");
                }

                if (isHotNow) {
                    wasHot = true;
                    wasCold = false;
                } else if (wasHot && 15.0 >= temp && temp >= -15.0) {
                    wasHot = false;
                    if (canClientTrigger("cool_down")) say("cool_down");
                }

                BlockPos pos = player.blockPosition();
                BlockState state = mc.level.getBlockState(pos);
                boolean isStuck = state.is(Blocks.COBWEB) || state.is(Blocks.SWEET_BERRY_BUSH);

                if (player.hasEffect(MobEffects.DARKNESS) && canClientTrigger("warden_darkness")) {
                    say("warden_darkness");
                } else if ((player.hasEffect(MobEffects.POISON) || player.hasEffect(MobEffects.WITHER)) && canClientTrigger("poison")) {
                    say("poison");
                } else if (isColdNow && canClientTrigger("freeze")) {
                    say("freeze");
                } else if (isHotNow && canClientTrigger("heat")) {
                    say("heat");
                } else if (isStuck && canClientTrigger("stuck")) {
                    say("stuck");
                } else if (6 >= player.getFoodData().getFoodLevel() && canClientTrigger("hunger")) {
                    say("hunger");
                } else {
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

        if (ownDialogue != null && !tickDialogue(ownDialogue, mc, player, true)) {
            ownDialogue = null;
            cooldownUntil = System.currentTimeMillis() + 5000L;
        }

        if (!worldDialogues.isEmpty()) {
            Iterator<Map.Entry<UUID, ActiveDialogue>> it = worldDialogues.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, ActiveDialogue> entry = it.next();
                Player speaker = mc.level.getPlayerByUUID(entry.getKey());
                if (speaker == null || speaker.isUnderWater() || !tickDialogue(entry.getValue(), mc, player, false)) {
                    it.remove();
                }
            }
        }
    }
}
