package com.dialogues.server;

import com.dialogues.DialoguesMod;
import com.dialogues.config.DialoguesConfig;
import com.dialogues.network.ModNetwork;
import com.dialogues.network.ServerBroadcastPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.common.util.TriState;

import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.AnimalTameEvent;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingUseTotemEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.entity.player.AnvilRepairEvent;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;


import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@EventBusSubscriber(modid = DialoguesMod.MOD_ID)
public class ServerDialogueHandler {
    private static volatile int lastObservedTick = -1;
    private static volatile long lastTickAdvanceMs = 0L;
    private static final Map<UUID, Long> LAST_HAND_DRINK_MS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_CHECKED_POS = new ConcurrentHashMap<>();
    private static final Map<UUID, java.util.Deque<ResourceLocation>> RECENT_BIOMES = new ConcurrentHashMap<>();

    private static boolean isServerPaused(MinecraftServer server) {
        if (server == null || !server.isRunning()) return true;
        if (server.isDedicatedServer() || server.isPublished()) return false;
        int curTick = server.getTickCount();
        long now = System.currentTimeMillis();
        if (curTick != lastObservedTick) {
            lastObservedTick = curTick;
            lastTickAdvanceMs = now;
            return false;
        }
        return (now - lastTickAdvanceMs) > 150L;
    }

    private static volatile int serverSessionId = 0;

    private record PlayerProfile(String voiceType, float voicePitch, String personality) {}

    private static class VialImpact {
        final UUID throwerUuid;
        final ResourceLocation dim;
        final double x, y, z;
        final long expiresAtMs;
        volatile boolean revivedSomeone = false;

        VialImpact(UUID throwerUuid, ResourceLocation dim, double x, double y, double z, long expiresAtMs) {
            this.throwerUuid = throwerUuid; this.dim = dim; this.x = x; this.y = y; this.z = z; this.expiresAtMs = expiresAtMs;
        }
    }
    private static final boolean COLD_SWEAT_LOADED = ModList.get().isLoaded("cold_sweat");
    private static final boolean THIRST_MOD_LOADED = ModList.get().isLoaded("thirst");
    private static final boolean VIAL_MOD_LOADED = ModList.get().isLoaded("vialofrevival");
    private static final boolean HANDOVER_MOD_LOADED = ModList.get().isLoaded("handoveryouritems");
    private static final boolean SCUBA_MOD_LOADED = ModList.get().isLoaded("scuba_gear");

    private static volatile Item cachedScubaHelmet = null;
    private static boolean scubaItemChecked = false;

    private static final PlayerProfile DEFAULT_PROFILE = new PlayerProfile("auto", 0.0f, "default");
    private static final Map<UUID, PlayerProfile> playerProfiles = new ConcurrentHashMap<>();
    private static final Map<UUID, byte[]> playerCustomSounds = new ConcurrentHashMap<>();
    private static final Map<UUID, Map<String, Long>> playerCooldowns = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, String> weatherStateByDim = new ConcurrentHashMap<>();
    private static final Map<String, String> raidStateById = new ConcurrentHashMap<>();
    private static final List<VialImpact> recentVialImpacts = new ArrayList<>();

    private static final Map<UUID, Long> GROUP_BANTER_CD = new ConcurrentHashMap<>(); private static final Map<ResourceLocation, Long> WORLD_BANTER_LOCK_UNTIL = new ConcurrentHashMap<>();
    private static volatile int LAST_BANTER_TOPIC = -1;
    private static final Map<UUID, Integer> ACTIVE_BANTER_TOPIC = new ConcurrentHashMap<>();
    private static final Set<UUID> WAS_IN_DARKNESS = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> WAS_STUCK = ConcurrentHashMap.newKeySet();

    private static volatile ScheduledExecutorService REPLY_SCHEDULER = null;
    private static final Set<ScheduledFuture<?>> PENDING_TASKS = ConcurrentHashMap.newKeySet();

    private static synchronized ScheduledExecutorService getScheduler() {
        if (REPLY_SCHEDULER == null || REPLY_SCHEDULER.isShutdown()) {
            REPLY_SCHEDULER = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "Dialogues!-ReplyScheduler");
                t.setDaemon(true);
                return t;
            });
        }
        return REPLY_SCHEDULER;
    }

    private static void scheduleOnServerThread(MinecraftServer server, long delayMs, Runnable task) {
        if (server == null || !server.isRunning()) return;
        final ScheduledFuture<?>[] holder = new ScheduledFuture<?>[1];
        ScheduledFuture<?> future = getScheduler().schedule(() -> {
            try {
                if (server.isRunning()) {
                    server.execute(task);
                }
            } finally {
                if (holder[0] != null) PENDING_TASKS.remove(holder[0]);
            }
        }, delayMs, TimeUnit.MILLISECONDS);
        holder[0] = future;
        if (future.isDone()) PENDING_TASKS.remove(future);
        else PENDING_TASKS.add(future);
    }


    private static final Set<String> VALID_VOICES = Set.of("auto", "harp", "flute", "guitar", "xylophone", "banjo", "bass");
    private static final Set<String> VALID_PERSONALITIES = Set.of("default", "optimist", "cynic", "cautious", "reckless");

    private static final Set<String> COMBAT_KEYS = Set.of(
            "totem_last", "totem_used", "low_hp", "call_help", "hurt", "fall", "fire",
            "explosion", "magic", "attack", "attack_passive", "sniper_hit", "friendly_fire_attack", "friendly_fire_hurt",
            "victory", "boss_kill", "item_broken", "ally_death", "ally_kill", "vial_revive",
            "raid_start", "raid_start_solo", "raid_victory", "raid_victory_solo", "raid_defeat", "raid_defeat_solo"
    );

    public static final Set<String> CRITICAL_KEYS = Set.of(
            "totem_last", "totem_used", "low_hp", "call_help", "ally_death", "ally_kill",
            "vial_revive", "raid_start", "raid_start_solo", "raid_victory", "raid_victory_solo", "raid_defeat", "raid_defeat_solo"
    );

    private static final Map<String, String> REPLY_TRIGGERS = Map.ofEntries(
            Map.entry("hurt", "reply_hurt"), Map.entry("low_hp", "reply_low_hp"), Map.entry("call_help", "reply_help"),
            Map.entry("rare_ore", "reply_rare_ore"), Map.entry("boss_kill", "reply_boss_kill"),
            Map.entry("totem_used", "reply_totem"), Map.entry("totem_last", "reply_totem"),
            Map.entry("handover_give", "reply_handover"), Map.entry("attack_passive", "reply_attack_passive"),
            Map.entry("dimension_overworld", "reply_dimension_overworld"), Map.entry("raid_start", "reply_raid_start"),
            Map.entry("raid_victory", "reply_raid_victory")
    );

    private static final Set<String> BAD_FOOD_IDS = Set.of(
            "minecraft:rotten_flesh", "minecraft:spider_eye", "minecraft:poisonous_potato", "minecraft:pufferfish",
            "minecraft:chicken", "minecraft:beef", "minecraft:porkchop", "minecraft:mutton", "minecraft:rabbit", "minecraft:cod", "minecraft:salmon"
    );
    public static boolean hasScubaHelmetEquipped(Player player) {
        if (!SCUBA_MOD_LOADED || player == null) return false;
        if (!scubaItemChecked) {
            scubaItemChecked = true;
            cachedScubaHelmet = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("scuba_gear", "scuba_helmet"));
        }
        if (cachedScubaHelmet == null || cachedScubaHelmet == Items.AIR) return false;
        return player.getItemBySlot(EquipmentSlot.HEAD).is(cachedScubaHelmet);
    }

    public static boolean canSpeakUnderwater(Player player) {
        if (!player.isEyeInFluidType(NeoForgeMod.WATER_TYPE.value())) return true;
        if (DialoguesConfig.COMMON.allowUnderwaterSpeechWithoutScuba.get()) return true;
        return hasScubaHelmetEquipped(player);
    }

    private static boolean areAllies(Player a, Player b) {
        if (a == null || b == null || a.getUUID().equals(b.getUUID())) return false;
        if (a.isAlliedTo(b)) return true;
        return DialoguesConfig.COMMON.treatAllPlayersAsAllies.get() && a.getTeam() == null && b.getTeam() == null;
    }

    private static boolean hasNearbyAlly(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        double radius = DialoguesConfig.COMMON.hearRadius.get();
        double radiusSq = radius * radius;
        for (ServerPlayer other : level.players()) {
            if (other != player && other.isAlive() && !other.isCreative() && !other.isSpectator()
                    && canSpeakUnderwater(other) && areAllies(player, other) && player.distanceToSqr(other) <= radiusSq) {
                return true;
            }
        }
        return false;
    }

    private static void tryTriggerHelpOrSelf(ServerPlayer player, String fallbackKey) {
        if (player == null || !player.isAlive()) return;
        if (hasNearbyAlly(player) && DialoguesConfig.COMMON.isTriggerEnabled("call_help")
                && isOffCooldown(player, "call_help", DialoguesConfig.COMMON.getCooldownMs("call_help"))) {
            tryTriggerDialogue(player, "call_help");
            return;
        }
        tryTriggerDialogue(player, fallbackKey);
    }

    public static void updatePlayerCustomSound(ServerPlayer sender, byte[] oggData) {
        if (sender == null || !DialoguesConfig.COMMON.allowCustomVoicesOnServer.get() || !canTrigger(sender, "custom_sound_sync", 5000L)) return;
        UUID id = sender.getUUID();
        boolean valid = com.dialogues.client.CustomVoiceSoundManager.isValidOggHeader(oggData);
        byte[] payload = valid ? oggData : new byte[0];
        if (valid) playerCustomSounds.put(id, payload);
        else playerCustomSounds.remove(id);
        if (sender.getServer() != null) {
            var pkt = new com.dialogues.network.ServerCustomSoundPacket(id, payload);
            for (ServerPlayer other : sender.getServer().getPlayerList().getPlayers()) {
                if (!other.getUUID().equals(id)) ModNetwork.sendToPlayer(other, pkt);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoginSyncSounds(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer joined)) return;
        commitCooldown(joined, "solo_idle", 45000L);
        commitCooldown(joined, "idle_chat", 30000L);
        if (joined.getServer() != null) {
            for (ServerPlayer sp : joined.getServer().getPlayerList().getPlayers()) {
                commitCooldown(sp, "solo_idle", 30000L);
            }
        }
        for (var entry : playerCustomSounds.entrySet()) {
            if (!entry.getKey().equals(joined.getUUID())) {
                ModNetwork.sendToPlayer(joined, new com.dialogues.network.ServerCustomSoundPacket(entry.getKey(), entry.getValue()));
            }
        }
    }
    public static void updatePlayerProfile(ServerPlayer sender, String voiceType, float voicePitch, String personality) {
        if (sender == null || !canTrigger(sender, "voice_sync", 500L)) return;
        String cleanType = (voiceType != null) ? voiceType.toLowerCase(Locale.ROOT).trim() : "auto";
        if (!VALID_VOICES.contains(cleanType)) cleanType = "auto";
        float cleanPitch = (Float.isNaN(voicePitch) || Float.isInfinite(voicePitch)) ? 0.0f : Math.max(0.0f, Math.min(1.5f, voicePitch));
        String cleanPers = (personality != null) ? personality.toLowerCase(Locale.ROOT).trim() : "default";
        if (!VALID_PERSONALITIES.contains(cleanPers)) cleanPers = "default";
        playerProfiles.put(sender.getUUID(), new PlayerProfile(cleanType, cleanPitch, cleanPers));
    }

    private static boolean hasUnopenedLootTable(RandomizableContainerBlockEntity container) {
        return container.saveWithoutMetadata(container.getLevel().registryAccess()).contains("LootTable");
    }

    public static boolean isOffCooldown(Player player, String category, long cooldownMs) {
        if (cooldownMs <= 0) return true;
        Map<String, Long> map = playerCooldowns.get(player.getUUID());
        if (map == null) return true;
        Long until = map.get(category);
        return until == null || System.currentTimeMillis() >= until;
    }

    public static void commitCooldown(Player player, String category, long cooldownMs) {
        if (cooldownMs <= 0) return;
        playerCooldowns.computeIfAbsent(player.getUUID(), k -> new ConcurrentHashMap<>()).put(category, System.currentTimeMillis() + cooldownMs);
    }

    public static boolean canTrigger(Player player, String category, long cooldownMs) {
        if (isOffCooldown(player, category, cooldownMs)) { commitCooldown(player, category, cooldownMs); return true; }
        return false;
    }
    private static final Set<String> THOUGHT_KEYS = Set.of(
            "thought_hostile", "thought_passive", "thought_boss", "thought_ally",
            "thought_weapon", "thought_armor", "thought_food", "thought_tool", "thought_item"
    );

    public static void handleThoughtRequest(ServerPlayer sender, String category, ResourceLocation targetId, UUID allyUuid) {
        if (sender == null || sender.isCreative() || sender.isSpectator() || !sender.isAlive() || !canSpeakUnderwater(sender)) return;
        if (!THOUGHT_KEYS.contains(category)) return;
        if (!canTrigger(sender, "thought_manual", 5000L)) return;

        ServerLevel level = sender.serverLevel();
        double radius = DialoguesConfig.COMMON.hearRadius.get();
        double radiusSq = radius * radius;
        PlayerProfile profile = playerProfiles.getOrDefault(sender.getUUID(), DEFAULT_PROFILE);
        int phraseIndex = "thought_ally".equals(category) ? ThreadLocalRandom.current().nextInt(5) : ThreadLocalRandom.current().nextInt(10000);
        ServerBroadcastPacket packet = new ServerBroadcastPacket(
                category, sender.getUUID(), profile.voiceType, profile.voicePitch, profile.personality, targetId, phraseIndex
        );
        for (ServerPlayer p : level.players()) {
            if (Math.abs(p.getX() - sender.getX()) <= radius && Math.abs(p.getZ() - sender.getZ()) <= radius && p.distanceToSqr(sender) <= radiusSq) {
                ModNetwork.sendToPlayer(p, packet);
            }
        }
        if ("thought_ally".equals(category) && allyUuid != null && sender.getServer() != null) {
            ServerPlayer ally = sender.getServer().getPlayerList().getPlayer(allyUuid);
            if (ally != null && ally != sender && ally.isAlive() && ally.serverLevel() == level && ally.distanceToSqr(sender) <= radiusSq) {
                WORLD_BANTER_LOCK_UNTIL.put(level.dimension().location(), System.currentTimeMillis() + 4500L);
                final UUID targetAllyId = allyUuid;
                final int pairedThoughtIdx = phraseIndex;
                getScheduler().schedule(() -> {
                    var srv = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
                    if (srv == null || isServerPaused(srv)) return;
                    srv.execute(() -> {
                        ServerPlayer targetAlly = srv.getPlayerList().getPlayer(targetAllyId);
                        if (targetAlly == null || !targetAlly.isAlive() || targetAlly.isSpectator() || !canSpeakUnderwater(targetAlly)) return;
                        if (!isOffCooldown(targetAlly, "reply_thought_ally", 5000L)) return;
                        ServerLevel lvl = targetAlly.serverLevel();
                        double r = DialoguesConfig.COMMON.hearRadius.get();
                        double rSq = r * r;
                        PlayerProfile prof = playerProfiles.getOrDefault(targetAlly.getUUID(), DEFAULT_PROFILE);
                        int idx = pairedThoughtIdx;
                        ServerBroadcastPacket replyPkt = new ServerBroadcastPacket("reply_thought_ally", targetAlly.getUUID(), prof.voiceType, prof.voicePitch, prof.personality, null, idx);
                        for (ServerPlayer p : lvl.players()) {
                            if (Math.abs(p.getX() - targetAlly.getX()) <= r && Math.abs(p.getZ() - targetAlly.getZ()) <= r && p.distanceToSqr(targetAlly) <= rSq) {
                                ModNetwork.sendToPlayer(p, replyPkt);
                            }
                        }
                    });
                }, 2800L, TimeUnit.MILLISECONDS);
            }
        }
    }
    public static boolean forceTriggerDialogue(ServerPlayer sender, String key, ResourceLocation targetId) {
        if (sender == null || key == null || key.isBlank()) return false;
        ServerLevel level = sender.serverLevel();
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) return false;
        double radius = DialoguesConfig.COMMON.hearRadius.get();
        double radiusSq = radius * radius;
        PlayerProfile profile = playerProfiles.getOrDefault(sender.getUUID(), DEFAULT_PROFILE);
        int phraseIndex = ThreadLocalRandom.current().nextInt(10000);
        ServerBroadcastPacket packet = new ServerBroadcastPacket(key.trim(), sender.getUUID(), profile.voiceType, profile.voicePitch, profile.personality, targetId, phraseIndex);
        for (ServerPlayer p : players) {
            if (Math.abs(p.getX() - sender.getX()) <= radius && Math.abs(p.getZ() - sender.getZ()) <= radius && p.distanceToSqr(sender) <= radiusSq) {
                ModNetwork.sendToPlayer(p, packet);
            }
        }
        return true;
    }

    public static boolean forceTriggerCustomText(ServerPlayer sender, String rawText) {
        if (sender == null || rawText == null || rawText.isBlank()) return false;
        String clean = rawText.trim();
        if (clean.length() > 240) clean = clean.substring(0, 240);
        ServerLevel level = sender.serverLevel();
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) return false;
        double radius = DialoguesConfig.COMMON.hearRadius.get();
        double radiusSq = radius * radius;
        PlayerProfile profile = playerProfiles.getOrDefault(sender.getUUID(), DEFAULT_PROFILE);
        ServerBroadcastPacket packet = new ServerBroadcastPacket("__raw__", sender.getUUID(), profile.voiceType, profile.voicePitch, clean, null, 0);
        for (ServerPlayer p : players) {
            if (Math.abs(p.getX() - sender.getX()) <= radius && Math.abs(p.getZ() - sender.getZ()) <= radius && p.distanceToSqr(sender) <= radiusSq) {
                ModNetwork.sendToPlayer(p, packet);
            }
        }
        return true;
    }

    public static void tryTriggerDialogue(ServerPlayer sender, String key) {
        tryTriggerDialogue(sender, key, null);
    }

    public static void tryTriggerDialogue(ServerPlayer sender, String key, ResourceLocation targetId) {
        if (sender == null || sender.isCreative() || sender.isSpectator() || !canSpeakUnderwater(sender)) return;
        boolean isTotem = "totem_used".equals(key) || "totem_last".equals(key);
        if (!isTotem && (!sender.isAlive() || sender.isDeadOrDying())) return;

        boolean isBanterStep = key.startsWith("banter_step_");
        if (!isBanterStep && !DialoguesConfig.COMMON.isTriggerEnabled(key)) return;
        if ("idle_chat".equals(key) && (System.currentTimeMillis() < GROUP_BANTER_CD.getOrDefault(sender.getUUID(), 0L) || System.currentTimeMillis() < WORLD_BANTER_LOCK_UNTIL.getOrDefault(sender.serverLevel().dimension().location(), 0L))) {
            return;
        }
        String baseConfigKey = isBanterStep ? "idle_chat" : key;

        if (!isBanterStep) {
            long personalCd = DialoguesConfig.COMMON.getCooldownMs(baseConfigKey);
            if (!isOffCooldown(sender, baseConfigKey, personalCd)) return;

            boolean isReply = baseConfigKey.startsWith("reply_");
            long globalReplyCd = DialoguesConfig.COMMON.globalReplyCooldownMs.get();
            if (isReply && !isOffCooldown(sender, "global_reply", globalReplyCd)) return;

            double chance = DialoguesConfig.COMMON.getChance(baseConfigKey);
            if (chance <= 0.0 || (chance < 1.0 && ThreadLocalRandom.current().nextDouble() >= chance)) return;

            boolean isCombat = COMBAT_KEYS.contains(baseConfigKey);
            String globalChannel = isCombat ? "global_combat" : "global_peace";
            long globalCd = isCombat ? DialoguesConfig.COMMON.globalCombatCooldownMs.get() : DialoguesConfig.COMMON.globalPeaceCooldownMs.get();
            boolean isCritical = CRITICAL_KEYS.contains(baseConfigKey);

            if (!isCritical && !isOffCooldown(sender, globalChannel, globalCd)) return;

            commitCooldown(sender, baseConfigKey, personalCd);
            if (isReply) commitCooldown(sender, "global_reply", globalReplyCd);
            if (!isCritical) commitCooldown(sender, globalChannel, globalCd);
            if (isCombat) {
                commitCooldown(sender, "idle_chat", 45000L);
                long untilB = System.currentTimeMillis() + 45000L;
                double rSq = DialoguesConfig.COMMON.hearRadius.get() * DialoguesConfig.COMMON.hearRadius.get();
                for (ServerPlayer sp : sender.serverLevel().players()) {
                    if (areAllies(sender, sp) && sp.distanceToSqr(sender) <= rSq) {
                        GROUP_BANTER_CD.put(sp.getUUID(), untilB);
                    }
                }
            }
        }

        ServerLevel level = sender.serverLevel();
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) return;

        double radius = DialoguesConfig.COMMON.hearRadius.get();
        double radiusSq = radius * radius;
        PlayerProfile profile = playerProfiles.getOrDefault(sender.getUUID(), DEFAULT_PROFILE);
        int phraseIndex = isBanterStep ? ACTIVE_BANTER_TOPIC.getOrDefault(sender.getUUID(), ThreadLocalRandom.current().nextInt(10000)) : ThreadLocalRandom.current().nextInt(10000);
        if ("idle_chat".equals(key)) {
            int topicIdx = Math.floorMod(phraseIndex, 6);
            if (topicIdx == LAST_BANTER_TOPIC) {
                topicIdx = (topicIdx + 1) % 6;
            }
            LAST_BANTER_TOPIC = topicIdx;
            phraseIndex = topicIdx;
            ACTIVE_BANTER_TOPIC.put(sender.getUUID(), topicIdx);
            GROUP_BANTER_CD.put(sender.getUUID(), System.currentTimeMillis() + 45000L);
        }

        ServerBroadcastPacket packet = new ServerBroadcastPacket(
                key, sender.getUUID(), profile.voiceType, profile.voicePitch, profile.personality, targetId, phraseIndex
        );

        List<ServerPlayer> nearbyAllies = null;
        String replyKey = DialoguesConfig.COMMON.enableMultiplayerReplies.get() ? REPLY_TRIGGERS.get(key) : null;

        for (ServerPlayer p : players) {
            if (Math.abs(p.getX() - sender.getX()) > radius || Math.abs(p.getZ() - sender.getZ()) > radius) continue;
            if (radiusSq >= p.distanceToSqr(sender)) {
                ModNetwork.sendToPlayer(p, packet);
                if (p != sender && p.isAlive() && !p.isCreative() && !p.isSpectator() && canSpeakUnderwater(p) && areAllies(sender, p)) {
                    if (nearbyAllies == null) nearbyAllies = new ArrayList<>();
                    nearbyAllies.add(p);
                }
            }
        }

        if (!DialoguesConfig.COMMON.enableMultiplayerReplies.get() || nearbyAllies == null || nearbyAllies.isEmpty()) return;

        if ("idle_chat".equals(key)) {
            int maxTurns = Math.min(4, Math.max(2, DialoguesConfig.COMMON.maxBanterTurns.get()));
            if (maxTurns >= 2) {
                List<UUID> participants = new ArrayList<>();
                participants.add(sender.getUUID());
                long untilBanter = System.currentTimeMillis() + 45000L;
                for (ServerPlayer ally : nearbyAllies) {
                    participants.add(ally.getUUID());
                    ACTIVE_BANTER_TOPIC.put(ally.getUUID(), phraseIndex);
                    GROUP_BANTER_CD.put(ally.getUUID(), untilBanter);
                }
                long banterDurationMs = (maxTurns * (long) Math.max(1500, DialoguesConfig.COMMON.replyDelayMaxMs.get())) + 30000L; WORLD_BANTER_LOCK_UNTIL.put(level.dimension().location(), System.currentTimeMillis() + banterDurationMs); scheduleBanterTurn(sender.getServer(), level.dimension(), participants, sender.getUUID(), 2, maxTurns, radiusSq);
            }
        } else if (replyKey != null) {
            ServerPlayer responder = nearbyAllies.get(ThreadLocalRandom.current().nextInt(nearbyAllies.size()));
            scheduleDelayedDialogue(sender.getServer(), level.dimension(), responder.getUUID(), sender.getUUID(), replyKey, targetId, radiusSq);
        }
    }
    private static void scheduleBanterTurn(MinecraftServer server, net.minecraft.resources.ResourceKey<Level> dimKey, List<UUID> participants,
                                           UUID lastSpeakerUuid, int turnNumber, int maxTurns, double maxDistSq) {
        if (server == null || turnNumber > maxTurns || participants.size() < 2) return;
        int minDelay = Math.max(0, DialoguesConfig.COMMON.replyDelayMinMs.get());
        int maxDelay = Math.max(minDelay, DialoguesConfig.COMMON.replyDelayMaxMs.get());
        long delayMs = (minDelay == maxDelay) ? minDelay : ThreadLocalRandom.current().nextLong(minDelay, maxDelay + 1L);

        scheduleOnServerThread(server, delayMs, () -> {
            ServerLevel level = server.getLevel(dimKey); if (level == null || !DialoguesConfig.COMMON.isTriggerEnabled("idle_chat")) return;
            ServerPlayer prevSpeaker = level.getServer().getPlayerList().getPlayer(lastSpeakerUuid);
            if (prevSpeaker == null || !prevSpeaker.isAlive() || prevSpeaker.level() != level) return;

            List<ServerPlayer> candidates = new ArrayList<>();
            for (UUID id : participants) {
                if (id.equals(lastSpeakerUuid)) continue;
                ServerPlayer candidate = level.getServer().getPlayerList().getPlayer(id);
                if (candidate != null && candidate.isAlive() && !candidate.isDeadOrDying() && !candidate.isCreative() && !candidate.isSpectator()
                        && candidate.level() == level && canSpeakUnderwater(candidate) && candidate.distanceToSqr(prevSpeaker) <= maxDistSq) {
                    candidates.add(candidate);
                }
            }
            if (candidates.isEmpty()) return;

            ServerPlayer nextSpeaker = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
            AABB box = new AABB(nextSpeaker.getX() - 10, nextSpeaker.getY() - 5, nextSpeaker.getZ() - 10,
                    nextSpeaker.getX() + 10, nextSpeaker.getY() + 5, nextSpeaker.getZ() + 10);
            Monster threat = level.getNearestEntity(Monster.class, TargetingConditions.forNonCombat().ignoreLineOfSight(),
                    nextSpeaker, nextSpeaker.getX(), nextSpeaker.getY(), nextSpeaker.getZ(), box);
            if (threat != null) return;

            tryTriggerDialogue(nextSpeaker, "banter_step_" + turnNumber, null);
            if (turnNumber < maxTurns) scheduleBanterTurn(server, dimKey, participants, nextSpeaker.getUUID(), turnNumber + 1, maxTurns, maxDistSq);
        });
    }

    private static void scheduleDelayedDialogue(MinecraftServer server, net.minecraft.resources.ResourceKey<Level> dimKey, UUID responderUuid,
                                                UUID targetUuid, String key, ResourceLocation targetId, double maxDistSq) {
        if (server == null) return;
        int minDelay = Math.max(0, DialoguesConfig.COMMON.replyDelayMinMs.get());
        int maxDelay = Math.max(minDelay, DialoguesConfig.COMMON.replyDelayMaxMs.get());
        long delayMs = (minDelay == maxDelay) ? minDelay : ThreadLocalRandom.current().nextLong(minDelay, maxDelay + 1L);

        scheduleOnServerThread(server, delayMs, () -> {
            ServerLevel level = server.getLevel(dimKey); if (level == null) return; ServerPlayer responder = server.getPlayerList().getPlayer(responderUuid);
            if (responder == null || !responder.isAlive() || responder.isDeadOrDying() || responder.level() != level) return;
            if (targetUuid != null) {
                ServerPlayer target = level.getServer().getPlayerList().getPlayer(targetUuid);
                if (target == null || !target.isAlive() || target.isDeadOrDying() || target.level() != level || responder.distanceToSqr(target) > maxDistSq) return;
            }
            tryTriggerDialogue(responder, key, targetId);
        });
    }

    private enum ReflectState { UNINITIALIZED, READY, FAILED }
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    private static volatile ReflectState thirstReflectState = ReflectState.UNINITIALIZED;
    private static Method serverGetThirstMethod = null;
    private static final Map<UUID, Integer> LAST_PLAYER_THIRST = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> LAST_PLAYER_HUNGER = new ConcurrentHashMap<>();

    private static volatile ReflectState coldSweatReflectState = ReflectState.UNINITIALIZED;
    private static Method csGetTempMethod = null;
    private static Object csBodyTrait = null;
    private static final Map<UUID, Double> LAST_PLAYER_TEMP = new ConcurrentHashMap<>();

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Double getColdSweatBodyTemp(ServerPlayer player) {
        if (!COLD_SWEAT_LOADED || player == null || coldSweatReflectState == ReflectState.FAILED) return null;
        try {
            if (coldSweatReflectState == ReflectState.UNINITIALIZED) {
                Class<?> tempUtilClass = Class.forName("com.momosoftworks.coldsweat.api.util.Temperature");
                Class<?> traitClass = Class.forName("com.momosoftworks.coldsweat.api.util.Temperature$Trait");
                try {
                    csBodyTrait = Enum.valueOf((Class<Enum>) traitClass, "BODY");
                } catch (IllegalArgumentException e) {
                    csBodyTrait = Enum.valueOf((Class<Enum>) traitClass, "CORE");
                }
                csGetTempMethod = tempUtilClass.getMethod("get", LivingEntity.class, traitClass);
                coldSweatReflectState = ReflectState.READY;
            }
            Object val = csGetTempMethod.invoke(null, player, csBodyTrait);
            return (val instanceof Number n) ? n.doubleValue() : null;
        } catch (Throwable t) {
            coldSweatReflectState = ReflectState.FAILED;
            LOGGER.warn("Dialogues!: Cold Sweat temperature API unavailable, disabling temperature triggers.", t);
            return null;
        }
    }

    private static Integer getServerThirstLevel(ServerPlayer player) {
        if (!THIRST_MOD_LOADED || player == null || thirstReflectState == ReflectState.FAILED) return null;
        try {
            if (serverGetThirstMethod == null) {
                Class<?> helperCls = Class.forName("cn.mlus.thirst.api.ThirstHelper");
                serverGetThirstMethod = helperCls.getMethod("getThirst", Player.class);
                thirstReflectState = ReflectState.READY;
            }
            Object val = serverGetThirstMethod.invoke(null, player);
            return (val instanceof Number n) ? n.intValue() : null;
        } catch (Throwable t) {
            thirstReflectState = ReflectState.FAILED;
            LOGGER.warn("Dialogues!: ThirstHelper.getThirst unavailable on 1.21.1, disabling thirst triggers.", t);
            return null;
        }
    }
    private static int countServerTotems(Player player) {
        int total = 0;
        for (int i = 0; player.getInventory().getContainerSize() > i; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(Items.TOTEM_OF_UNDYING)) total += stack.getCount();
        }
        return total;
    }

    private static int countItemInInventory(Player player, Item item) {
        int total = 0;
        for (int i = 0; player.getInventory().getContainerSize() > i; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.getItem() == item) total += stack.getCount();
        }
        return total;
    }

    private static boolean isBadFood(ItemStack stack, Player player) {
        if (stack.isEmpty()) return false;
        ResourceLocation regName = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (regName != null) {
            String id = regName.toString();
            if (BAD_FOOD_IDS.contains(id) || id.contains("raw_") || id.contains("rotten")) return true;
        }
        try {
            FoodProperties props = stack.get(DataComponents.FOOD);
            if (props != null) {
                for (var pair : props.effects()) {
                    MobEffectInstance inst = pair.effect();
                    if (inst != null && !inst.getEffect().value().isBeneficial()) return true;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerHandOverInteract(PlayerInteractEvent.EntityInteract event) {
        if (!HANDOVER_MOD_LOADED || event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof ServerPlayer giver) || !(event.getTarget() instanceof ServerPlayer receiver)) return;
        if (giver.getUUID().equals(receiver.getUUID()) || giver.isCreative() || giver.isSpectator() || receiver.isSpectator()) return;

        InteractionHand hand = event.getHand();
        ItemStack beforeStack = giver.getItemInHand(hand);
        if (beforeStack.isEmpty()) return;

        Item itemType = beforeStack.getItem();
        int beforeGiverCount = beforeStack.getCount();
        int beforeReceiverCount = countItemInInventory(receiver, itemType);

        MinecraftServer server = giver.getServer();
        if (server != null) {
            UUID giverId = giver.getUUID();
            UUID receiverId = receiver.getUUID();
            server.execute(() -> {
                ServerPlayer g = server.getPlayerList().getPlayer(giverId);
                ServerPlayer r = server.getPlayerList().getPlayer(receiverId);
                if (g == null || r == null || !g.isAlive() || !r.isAlive()) return;
                ItemStack afterStack = g.getItemInHand(hand);
                int afterGiverCount = (afterStack.getItem() == itemType) ? afterStack.getCount() : 0;
                int afterReceiverCount = countItemInInventory(r, itemType);
                if (afterGiverCount < beforeGiverCount && afterReceiverCount > beforeReceiverCount) {
                    tryTriggerDialogue(g, "handover_give");
                }
            });
        }
    }

    @SubscribeEvent
    public static void onVialEntityLeave(EntityLeaveLevelEvent event) {
        if (!VIAL_MOD_LOADED || event.getLevel().isClientSide()) return;
        if (event.getEntity().getRemovalReason() != net.minecraft.world.entity.Entity.RemovalReason.DISCARDED && event.getEntity().getRemovalReason() != net.minecraft.world.entity.Entity.RemovalReason.KILLED) return;
        if (!(event.getEntity() instanceof Projectile proj) || !(proj.getOwner() instanceof ServerPlayer thrower)) return;

        ResourceLocation entityId = BuiltInRegistries.ENTITY_TYPE.getKey(proj.getType());
        if (entityId != null && "vialofrevival".equals(entityId.getNamespace())) {
            long now = System.currentTimeMillis();
            VialImpact impact = new VialImpact(thrower.getUUID(), event.getLevel().dimension().location(), proj.getX(), proj.getY(), proj.getZ(), now + 550L);
            synchronized (recentVialImpacts) {
                recentVialImpacts.removeIf(v -> now >= v.expiresAtMs);
                recentVialImpacts.add(impact);
            }
            MinecraftServer server = thrower.getServer();
            if (server != null) {
                scheduleOnServerThread(server, 600L, () -> {
                    boolean shouldTriggerMiss;
                    synchronized (recentVialImpacts) {
                        recentVialImpacts.remove(impact);
                        shouldTriggerMiss = !impact.revivedSomeone;
                    }
                    if (shouldTriggerMiss) {
                        ServerPlayer p = server.getPlayerList().getPlayer(impact.throwerUuid);
                        if (p != null && p.isAlive()) tryTriggerDialogue(p, "vial_miss");
                    }
                });
            }
        }
    }
    @SubscribeEvent
    public static void onPlayerGameModeChange(PlayerEvent.PlayerChangeGameModeEvent event) {
        if (!VIAL_MOD_LOADED || !(event.getEntity() instanceof ServerPlayer revived)) return;
        if (event.getCurrentGameMode() != GameType.SPECTATOR || event.getNewGameMode() != GameType.SURVIVAL) return;

        long now = System.currentTimeMillis();
        ResourceLocation dim = revived.level().dimension().location();
        UUID reviverUuid = null;

        synchronized (recentVialImpacts) {
            recentVialImpacts.removeIf(v -> now >= v.expiresAtMs);
            VialImpact best = null;
            double bestDistSq = 256.0;
            for (VialImpact impact : recentVialImpacts) {
                if (impact.revivedSomeone || !impact.dim.equals(dim) || impact.throwerUuid.equals(revived.getUUID())) continue;
                double dx = revived.getX() - impact.x, dy = revived.getY() - impact.y, dz = revived.getZ() - impact.z;
                double dSq = dx * dx + dy * dy + dz * dz;
                if (dSq <= bestDistSq) {
                    bestDistSq = dSq;
                    best = impact;
                }
            }
            if (best != null) {
                best.revivedSomeone = true;
                reviverUuid = best.throwerUuid;
                recentVialImpacts.remove(best);
            }
        }

        if (reviverUuid != null && revived.getServer() != null) {
            ServerPlayer reviver = revived.getServer().getPlayerList().getPlayer(reviverUuid);
            if (reviver != null && reviver.isAlive() && reviver.level() == revived.level()) tryTriggerDialogue(reviver, "vial_revive");
        }
    }

    @SubscribeEvent
    public static void onFoodEaten(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative()) return;
        if (event.getItem().has(DataComponents.FOOD)) {
            tryTriggerDialogue(player, isBadFood(event.getItem(), player) ? "eat_bad" : "eat");
        } else if (event.getItem().getUseAnimation() == UseAnim.DRINK) {
            tryTriggerDialogue(player, "drink");
        }
    }

    @SubscribeEvent
    public static void onItemBroken(PlayerDestroyItemEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative() && event.getOriginal().isDamageableItem()) {
            tryTriggerDialogue(player, "item_broken");
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockBroken(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || player.isCreative()) return;
        if (!player.hasCorrectToolForDrops(event.getState())) return;
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(event.getState().getBlock());
        if (DialoguesConfig.COMMON.isValuableOre(blockId)) tryTriggerDialogue(player, "rare_ore", blockId);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getUseBlock() == TriState.FALSE) return;
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) return;
        if (event.getLevel().getBlockEntity(event.getPos()) instanceof RandomizableContainerBlockEntity container && hasUnopenedLootTable(container)) {
            tryTriggerDialogue(player, "loot_chest");
        }
    }

    @SubscribeEvent
    public static void onItemFished(ItemFishedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative() && !player.isSpectator() && !event.getDrops().isEmpty()) {
            tryTriggerDialogue(player, "fishing");
        }
    }

    @SubscribeEvent
    public static void onAnimalTame(AnimalTameEvent event) {
        if (event.getTamer() instanceof ServerPlayer player && !player.isCreative()) tryTriggerDialogue(player, "tame");
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        UUID uuid = player.getUUID();
        LAST_PLAYER_TEMP.remove(uuid);
        LAST_PLAYER_THIRST.remove(uuid);
        LAST_PLAYER_HUNGER.remove(uuid);
        RECENT_BIOMES.remove(uuid);
        RECENT_BIOMES.remove(uuid);
        WAS_IN_DARKNESS.remove(uuid); LAST_HAND_DRINK_MS.remove(uuid); LAST_CHECKED_POS.remove(uuid);
        WAS_STUCK.remove(uuid);
        if (player.isCreative() || player.isSpectator()) return;
        ResourceLocation fromDim = event.getFrom().location();
        ResourceLocation toDim = event.getTo().location();
        if (toDim.equals(Level.OVERWORLD.location()) && (fromDim.equals(Level.NETHER.location()) || fromDim.equals(Level.END.location()))) tryTriggerDialogue(player, "dimension_overworld");
        else if (toDim.equals(Level.NETHER.location())) tryTriggerDialogue(player, "dimension_nether");
        else if (toDim.equals(Level.END.location())) tryTriggerDialogue(player, "dimension_end");
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Vec3 pos = event.getExplosion().center();
        for (ServerPlayer p : level.players()) {
            if (!p.isCreative() && !p.isSpectator() && p.isAlive() && 196.0 >= p.distanceToSqr(pos)) tryTriggerDialogue(p, "explosion");
        }
    }
    @SubscribeEvent
    public static void onServerStarted(net.neoforged.neoforge.event.server.ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        int session = ++serverSessionId;
        scheduleStatusLoop(server, session);
        scheduleWorldLoop(server, session);
        scheduleBanterLoop(server, session);
    }

    private static void scheduleStatusLoop(MinecraftServer server, int session) {
        if (server == null || !server.isRunning() || serverSessionId != session) return;
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            if (!server.isRunning() || serverSessionId != session) return;
            if (isServerPaused(server) || server.getPlayerCount() == 0) { scheduleStatusLoop(server, session); return; }
            for (ServerLevel level : server.getAllLevels()) {
                if (level.players().isEmpty()) continue;
                boolean canBeDark = !level.dimensionType().hasCeiling() && !level.dimensionType().hasFixedTime();
                for (ServerPlayer p : level.players()) {
                    if (p.isCreative() || p.isSpectator() || !p.isAlive()) continue;
                    UUID pid = p.getUUID();

                    int curFood = p.getFoodData().getFoodLevel();
                    long curPosLong = p.blockPosition().asLong();
                    Long prevPosLong = LAST_CHECKED_POS.put(pid, curPosLong);
                    boolean movedBlock = (prevPosLong == null || prevPosLong != curPosLong);
                    if (movedBlock && DialoguesConfig.COMMON.isTriggerEnabled("biome_enter")) p.level().getBiome(p.blockPosition()).unwrapKey().ifPresent(bKey -> {
                        ResourceLocation curBiome = bKey.location();
                        java.util.Deque<ResourceLocation> hist = RECENT_BIOMES.computeIfAbsent(pid, k -> new java.util.ArrayDeque<>(4));
                        if (hist.isEmpty()) {
                            hist.addLast(curBiome);
                        } else if (!hist.contains(curBiome)) {
                            if (hist.size() >= 4) hist.removeFirst();
                            hist.addLast(curBiome);
                            tryTriggerDialogue(p, "biome_enter", curBiome);
                        }
                    });
                    Integer prevFood = LAST_PLAYER_HUNGER.put(pid, curFood);
                    if (prevFood != null && prevFood > 6 && curFood <= 6) {
                        tryTriggerDialogue(p, "hunger");
                    }

                    BlockState state = (movedBlock || WAS_STUCK.contains(pid)) && DialoguesConfig.COMMON.isTriggerEnabled("stuck") ? level.getBlockState(p.blockPosition()) : Blocks.AIR.defaultBlockState();
                    boolean isStuckNow = state.is(Blocks.COBWEB) || state.is(Blocks.SWEET_BERRY_BUSH);
                    if (isStuckNow) {
                        if (WAS_STUCK.add(pid)) tryTriggerDialogue(p, "stuck");
                    } else {
                        WAS_STUCK.remove(pid);
                    }

                    boolean isDarkNow = movedBlock && canBeDark && DialoguesConfig.COMMON.isTriggerEnabled("darkness") && !p.hasEffect(MobEffects.NIGHT_VISION)
                            && level.getBrightness(LightLayer.BLOCK, p.blockPosition()) <= 4
                            && level.getBrightness(LightLayer.SKY, p.blockPosition()) <= 4;
                    if (isDarkNow) {
                        if (WAS_IN_DARKNESS.add(pid)) tryTriggerDialogue(p, "darkness");
                    } else {
                        WAS_IN_DARKNESS.remove(pid);
                    }

                    if (COLD_SWEAT_LOADED && coldSweatReflectState != ReflectState.FAILED) {
                        Double curT = getColdSweatBodyTemp(p);
                        if (curT != null) {
                            Double prevT = LAST_PLAYER_TEMP.put(pid, curT);
                            if (prevT != null) {
                                if (curT >= 100.0 && prevT < 100.0) tryTriggerDialogue(p, "heat");
                                else if (curT <= -100.0 && prevT > -100.0) tryTriggerDialogue(p, "freeze");
                                else if (prevT >= 80.0 && curT <= 35.0) tryTriggerDialogue(p, "cool_down");
                                else if (prevT <= -80.0 && curT >= -35.0) tryTriggerDialogue(p, "warm_up");
                            }
                        }
                    }

                    if (THIRST_MOD_LOADED && thirstReflectState != ReflectState.FAILED) {
                        Integer curThirst = getServerThirstLevel(p);
                        if (curThirst != null) {
                            Integer prevThirst = LAST_PLAYER_THIRST.put(pid, curThirst);
                            if (p.tickCount >= 40 && prevThirst != null && curThirst > prevThirst && !p.isUsingItem() && p.getMainHandItem().isEmpty()) { LAST_HAND_DRINK_MS.put(pid, System.currentTimeMillis()); tryTriggerDialogue(p, "hand"); } else if (prevThirst != null && prevThirst > 6 && curThirst <= 6) { tryTriggerDialogue(p, "thirst"); }
                        }
                    }
                }
            }
            scheduleStatusLoop(server, session);
        }, java.util.concurrent.CompletableFuture.delayedExecutor(1000L, java.util.concurrent.TimeUnit.MILLISECONDS, server));
    }
    private static void scheduleWorldLoop(MinecraftServer server, int session) {
        if (server == null || !server.isRunning() || serverSessionId != session) return;
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            if (!server.isRunning() || serverSessionId != session) return;
            if (isServerPaused(server) || server.getPlayerCount() == 0) { scheduleWorldLoop(server, session); return; }
            for (ServerLevel level : server.getAllLevels()) {
                if (level.dimension().equals(Level.OVERWORLD)) {
                    String state = level.isThundering() ? "thunder" : (level.isRaining() ? "rain" : "clear");
                    String prev = weatherStateByDim.put(level.dimension().location(), state);
                    if (prev != null && !prev.equals(state) && !state.equals("clear")) {
                        String key = state.equals("thunder") ? "weather_thunder" : "weather_rain";
                        for (ServerPlayer p : level.players()) {
                            if (!p.isCreative() && !p.isSpectator() && p.isAlive() && level.canSeeSky(p.blockPosition())) tryTriggerDialogue(p, key);
                        }
                    }
                }

                String dimPrefix = level.dimension().location().toString() + ":";
                Set<String> activeRaidKeys = new HashSet<>();
                for (ServerPlayer p : level.players()) {
                    if (p.isCreative() || p.isSpectator() || !p.isAlive()) continue;
                    Raid raid = (DialoguesConfig.COMMON.isTriggerEnabled("raid_start") || DialoguesConfig.COMMON.isTriggerEnabled("raid_victory")) ? level.getRaidAt(p.blockPosition()) : null;
                    if (raid == null) continue;
                    String rKey = dimPrefix + raid.getId();
                    activeRaidKeys.add(rKey);
                    String currentRaidState = raid.isVictory() ? "victory" : (raid.isLoss() ? "defeat" : (raid.isActive() ? "active" : null));
                    if (currentRaidState == null) continue;
                    String prevRaidState = raidStateById.put(rKey, currentRaidState);
                    if (!currentRaidState.equals(prevRaidState)) {
                        boolean solo = !hasNearbyAlly(p);
                        String triggerKey = switch (currentRaidState) {
                            case "victory" -> solo ? "raid_victory_solo" : "raid_victory";
                            case "defeat" -> solo ? "raid_defeat_solo" : "raid_defeat";
                            default -> solo ? "raid_start_solo" : "raid_start";
                        };
                        for (ServerPlayer participant : level.players()) {
                            if (!participant.isCreative() && !participant.isSpectator() && participant.isAlive() && level.getRaidAt(participant.blockPosition()) == raid) {
                                tryTriggerDialogue(participant, triggerKey);
                            }
                        }
                    }
                }
                raidStateById.keySet().removeIf(k -> k.startsWith(dimPrefix) && !activeRaidKeys.contains(k));
            }
            scheduleWorldLoop(server, session);
        }, java.util.concurrent.CompletableFuture.delayedExecutor(5000L, java.util.concurrent.TimeUnit.MILLISECONDS, server));
    }

    private static void scheduleBanterLoop(MinecraftServer server, int session) {
        if (server == null || !server.isRunning() || serverSessionId != session) return;
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            if (!server.isRunning() || serverSessionId != session) return;
            if (isServerPaused(server)) { scheduleBanterLoop(server, session); return; }
            for (ServerLevel level : server.getAllLevels()) {
                List<ServerPlayer> players = level.players();
                if (players.isEmpty()) continue;
                ServerPlayer speaker = players.get(ThreadLocalRandom.current().nextInt(players.size()));
                if (speaker.isCreative() || speaker.isSpectator() || !canSpeakUnderwater(speaker) || !speaker.isAlive()) continue;

                AABB box = new AABB(speaker.getX() - 12, speaker.getY() - 6, speaker.getZ() - 12, speaker.getX() + 12, speaker.getY() + 6, speaker.getZ() + 12);
                Monster threat = level.getNearestEntity(Monster.class, TargetingConditions.forNonCombat().ignoreLineOfSight(), speaker, speaker.getX(), speaker.getY(), speaker.getZ(), box);
                if (threat != null) continue;

                if (players.size() >= 2 && DialoguesConfig.COMMON.isTriggerEnabled("idle_chat") && hasNearbyAlly(speaker)) {
                    tryTriggerDialogue(speaker, "idle_chat");
                } else if (DialoguesConfig.COMMON.isTriggerEnabled("solo_idle") && !hasNearbyAlly(speaker)) {
                    tryTriggerDialogue(speaker, "solo_idle");
                }
            }
            scheduleBanterLoop(server, session);
        }, java.util.concurrent.CompletableFuture.delayedExecutor(15000L, java.util.concurrent.TimeUnit.MILLISECONDS, server));
    }
    @SubscribeEvent
    public static void onTotemUsed(LivingUseTotemEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative()) {
            if (!canTrigger(player, "totem_anti_dup", 200L)) return;
            int remainingAfterUse = Math.max(0, countServerTotems(player) - 1);
            tryTriggerDialogue(player, (remainingAfterUse == 0) ? "totem_last" : "totem_used");
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onInventoryTotemSaved(LivingDeathEvent event) {
        if (!event.isCanceled()) return;
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative()) {
            if (!canTrigger(player, "totem_anti_dup", 200L)) return;
            int remaining = countServerTotems(player);
            tryTriggerDialogue(player, (remaining == 0) ? "totem_last" : "totem_used");
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingHurt(LivingDamageEvent.Pre event) {
        
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        String dmgType = source.getMsgId();

        ServerPlayer attackerPlayer = (source.getEntity() instanceof ServerPlayer sp) ? sp : null;
        boolean isFriendlyFire = (target instanceof ServerPlayer tp && attackerPlayer != null && !attackerPlayer.getUUID().equals(tp.getUUID()) && areAllies(attackerPlayer, tp));
        ResourceLocation attackerEntityId = (source.getEntity() != null) ? BuiltInRegistries.ENTITY_TYPE.getKey(source.getEntity().getType()) : null;

        if (target instanceof ServerPlayer player && !player.isCreative() && player.isAlive()) {
            float remHp = player.getHealth() - event.getNewDamage();
            if (remHp <= 0.0f) return;

            if (isFriendlyFire && event.getNewDamage() >= 1.0f) {
                tryTriggerDialogue(player, "friendly_fire_hurt");
            } else if (!dmgType.contains("explosion") && !dmgType.equals("fireworks")) {
                boolean isEnv = dmgType.equals("fall") || dmgType.equals("inFire") || dmgType.equals("onFire") || dmgType.equals("lava") || dmgType.equals("inWall") || dmgType.contains("cold") || dmgType.contains("hot");
                if (isEnv || !player.isBlocking()) {
                    boolean isCombatOrFall = source.getEntity() != null || dmgType.equals("arrow") || dmgType.equals("trident") || dmgType.equals("fireball") || dmgType.equals("mob_projectile") || dmgType.equals("fall");
                    if (6.0f >= remHp && isCombatOrFall) tryTriggerHelpOrSelf(player, "low_hp");
                    else if (dmgType.contains("cold") || dmgType.equals("freeze")) tryTriggerDialogue(player, "freeze");
                    else if (dmgType.contains("hot")) tryTriggerDialogue(player, "heat");
                    else if ((dmgType.equals("fall") || dmgType.equals("stalagmite") || dmgType.equals("flyIntoWall")) && event.getNewDamage() >= 1.5f) tryTriggerDialogue(player, "fall");
                    else if (dmgType.equals("inFire") || dmgType.equals("onFire") || dmgType.equals("lava") || dmgType.equals("hotFloor")) tryTriggerDialogue(player, "fire");
                    else if ((dmgType.equals("magic") || dmgType.equals("indirectMagic") || dmgType.equals("wither") || dmgType.equals("thorns")) && event.getNewDamage() >= 2.0f) tryTriggerDialogue(player, "magic");
                    else if ((source.getEntity() != null || dmgType.equals("arrow") || dmgType.equals("trident") || dmgType.equals("fireball") || dmgType.equals("mob_projectile")) && event.getNewDamage() >= 2.0f) tryTriggerDialogue(player, "hurt", attackerEntityId);
                }
            }
        }
        if (attackerPlayer != null && !attackerPlayer.isCreative() && attackerPlayer.isAlive() && event.getNewDamage() >= 1.0f) {
            if (attackerPlayer.getUUID().equals(target.getUUID())) return;
            if (isFriendlyFire) {
                double radius = DialoguesConfig.COMMON.hearRadius.get();
                scheduleDelayedDialogue(attackerPlayer.getServer(), attackerPlayer.serverLevel().dimension(), attackerPlayer.getUUID(), target.getUUID(), "friendly_fire_attack", null, radius * radius);
                return;
            }
            if (event.getNewDamage() < 2.0f) return;
            ResourceLocation targetEntityId = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
            double distSq = attackerPlayer.distanceToSqr(target);
            boolean isRanged = dmgType.equals("arrow") || dmgType.equals("trident") || source.getDirectEntity() != attackerPlayer;
            if (isRanged && distSq >= 256.0) { tryTriggerDialogue(attackerPlayer, "sniper_hit", targetEntityId); return; }
            boolean isEnemy = target instanceof Monster || target instanceof Player;
            boolean isAggro = target instanceof Monster m && m.getTarget() != null && m.getTarget().getUUID().equals(attackerPlayer.getUUID());
            if (isEnemy || isAggro) tryTriggerDialogue(attackerPlayer, "attack", targetEntityId);
            else if (target instanceof net.minecraft.world.entity.AgeableMob || target instanceof net.minecraft.world.entity.animal.AbstractGolem || target instanceof net.minecraft.world.entity.ambient.AmbientCreature || target instanceof net.minecraft.world.entity.animal.WaterAnimal) tryTriggerDialogue(attackerPlayer, "attack_passive", targetEntityId);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingDeath(LivingDeathEvent event) {
        
        LivingEntity victim = event.getEntity();
        ServerPlayer killer = (event.getSource().getEntity() instanceof ServerPlayer sp) ? sp : null;

        if (victim instanceof ServerPlayer deadPlayer && deadPlayer.level() instanceof ServerLevel level) {
            UUID deadId = deadPlayer.getUUID();
            ACTIVE_BANTER_TOPIC.remove(deadId);
            WAS_IN_DARKNESS.remove(deadId);
            WAS_STUCK.remove(deadId);
            double radius = DialoguesConfig.COMMON.hearRadius.get();
            double radiusSq = radius * radius;
            ServerPlayer closestAlly = null;
            double bestDistSq = radiusSq;
            for (ServerPlayer p : level.players()) {
                if (p != deadPlayer && p != killer && p.isAlive() && !p.isCreative() && !p.isSpectator() && canSpeakUnderwater(p) && areAllies(deadPlayer, p)) {
                    double dSq = p.distanceToSqr(deadPlayer);
                    if (dSq <= bestDistSq) { bestDistSq = dSq; closestAlly = p; }
                }
            }
            if (closestAlly != null) scheduleDelayedDialogue(level.getServer(), level.dimension(), closestAlly.getUUID(), null, "ally_death", null, radiusSq);
        }

        if (killer == null || killer.isCreative() || !killer.isAlive() || killer.getUUID().equals(victim.getUUID())) return;
        ResourceLocation victimId = BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType());
        if (DialoguesConfig.COMMON.isBossEntity(victimId) || (victim.getMaxHealth() >= 100.0f && victim instanceof Monster)) {
            tryTriggerDialogue(killer, "boss_kill", victimId); return;
        }
        if (victim instanceof Player deadTarget) {
            tryTriggerDialogue(killer, areAllies(killer, deadTarget) ? "ally_kill" : "victory", victimId); return;
        }
        if (!(victim instanceof Monster)) return;

        UUID vUuid = victim.getUUID(), kUuid = killer.getUUID();
        AABB box = new AABB(killer.getX() - 12, killer.getY() - 6, killer.getZ() - 12, killer.getX() + 12, killer.getY() + 6, killer.getZ() + 12);
        for (Monster m : killer.level().getEntitiesOfClass(Monster.class, box)) {
            if (m.isAlive() && !m.getUUID().equals(vUuid) && m.getTarget() != null && m.getTarget().getUUID().equals(kUuid)) return;
        }
        tryTriggerDialogue(killer, "victory", victimId);
    }

    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator() || !player.isAlive()) return;
        if (SCUBA_MOD_LOADED && event.getSlot() == EquipmentSlot.HEAD && hasScubaHelmetEquipped(player) && player.isEyeInFluidType(NeoForgeMod.WATER_TYPE.value())) {
            tryTriggerDialogue(player, "scuba_dive");
            return;
        }
        if (!event.getTo().isEmpty() && event.getSlot().isArmor()) {
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(event.getTo().getItem());
            tryTriggerDialogue(player, "equip_item", itemId);
            MinecraftServer srv = player.getServer();
            if (srv != null) {
                UUID speakerId = player.getUUID();
                scheduleOnServerThread(srv, 2600L, () -> {
                    ServerPlayer sp = srv.getPlayerList().getPlayer(speakerId);
                    if (sp == null || !sp.isAlive()) return;
                    ServerPlayer ally = sp.serverLevel().getPlayers(p -> p != sp && p.isAlive() && !p.isSpectator() && p.distanceToSqr(sp) <= 256.0).stream().findFirst().orElse(null);
                    if (ally != null) {
                        tryTriggerDialogue(ally, "reply_equip_item", itemId);
                    }
                });
            }
        }
    }
    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide || player.isCreative() || player.isSpectator() || !player.isAlive()) return;
        if (!event.getCrafting().isEmpty()) {
            tryTriggerDialogue(player, "craft_item", BuiltInRegistries.ITEM.getKey(event.getCrafting().getItem()));
        }
    }

    @SubscribeEvent
    public static void onAnvilRepair(AnvilRepairEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide || player.isCreative() || player.isSpectator() || !player.isAlive()) return;
        if (!event.getOutput().isEmpty()) {
            tryTriggerDialogue(player, "anvil_use", BuiltInRegistries.ITEM.getKey(event.getOutput().getItem()));
        }
    }

    @SubscribeEvent
    public static void onLivingBreathe(LivingBreatheEvent event) {
        if (!SCUBA_MOD_LOADED) return;
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator() || !player.isAlive()) return;
        if (player.isEyeInFluidType(NeoForgeMod.WATER_TYPE.value()) && hasScubaHelmetEquipped(player)) {
            tryTriggerDialogue(player, "scuba_dive");
        }
    }

    @SubscribeEvent
    public static void onEffectAdded(MobEffectEvent.Added event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator() || !player.isAlive()) return;
        var effect = event.getEffectInstance().getEffect();
        if (effect == MobEffects.POISON && (System.currentTimeMillis() - LAST_HAND_DRINK_MS.getOrDefault(player.getUUID(), 0L)) < 6500L) return; if (effect == MobEffects.POISON || effect == MobEffects.WITHER) {
            tryTriggerDialogue(player, "poison");
        } else if (effect == MobEffects.DARKNESS) {
            tryTriggerDialogue(player, "warden_darkness");
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID uuid = event.getEntity().getUUID();
        playerCooldowns.remove(uuid);
        playerProfiles.remove(uuid);
        playerCustomSounds.remove(uuid);
        LAST_PLAYER_THIRST.remove(uuid);
        LAST_PLAYER_HUNGER.remove(uuid);
        RECENT_BIOMES.remove(uuid);
        LAST_PLAYER_TEMP.remove(uuid);
        GROUP_BANTER_CD.remove(uuid);
        ACTIVE_BANTER_TOPIC.remove(uuid);
        WAS_IN_DARKNESS.remove(uuid); LAST_HAND_DRINK_MS.remove(uuid); LAST_CHECKED_POS.remove(uuid);
        WAS_STUCK.remove(uuid);
    }

    @SubscribeEvent
    public static void onLevelUnload(net.neoforged.neoforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            ResourceLocation dimLoc = sl.dimension().location();
            weatherStateByDim.remove(dimLoc); WORLD_BANTER_LOCK_UNTIL.remove(dimLoc);
            String prefix = dimLoc.toString() + ":";
            raidStateById.keySet().removeIf(k -> k.startsWith(prefix));
            synchronized (recentVialImpacts) { recentVialImpacts.removeIf(v -> v.dim.equals(dimLoc)); }
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) { serverSessionId++;
        for (ScheduledFuture<?> task : PENDING_TASKS) {
            task.cancel(false);
        }
        PENDING_TASKS.clear(); if (REPLY_SCHEDULER != null) { REPLY_SCHEDULER.shutdownNow(); REPLY_SCHEDULER = null; }
        playerCooldowns.clear();
        playerProfiles.clear();
        playerCustomSounds.clear();
        LAST_PLAYER_THIRST.clear();
        LAST_PLAYER_HUNGER.clear();
        RECENT_BIOMES.clear();
        LAST_PLAYER_TEMP.clear();
        weatherStateByDim.clear();
        raidStateById.clear();
        GROUP_BANTER_CD.clear(); WORLD_BANTER_LOCK_UNTIL.clear();
        ACTIVE_BANTER_TOPIC.clear();
        WAS_IN_DARKNESS.clear(); LAST_HAND_DRINK_MS.clear(); LAST_CHECKED_POS.clear();
        WAS_STUCK.clear();
        LAST_BANTER_TOPIC = -1;
        synchronized (recentVialImpacts) { recentVialImpacts.clear(); }
    }
}