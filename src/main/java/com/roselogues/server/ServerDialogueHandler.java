package com.roselogues.server;

import com.roselogues.RoseloguesMod;
import com.roselogues.config.RoseloguesConfig;
import com.roselogues.network.ModNetwork;
import com.roselogues.network.ServerBroadcastPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.AnimalTameEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingUseTotemEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.event.entity.player.PlayerDestroyItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@Mod.EventBusSubscriber(modid = RoseloguesMod.MOD_ID)
public class ServerDialogueHandler {

    private record VoiceData(String voiceType, float voicePitch) {}

    private static class VialImpact {
        final UUID throwerUuid;
        final ResourceLocation dim;
        final double x, y, z;
        final long expiresAtMs;
        volatile boolean revivedSomeone = false;

        VialImpact(UUID throwerUuid, ResourceLocation dim, double x, double y, double z, long expiresAtMs) {
            this.throwerUuid = throwerUuid;
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.expiresAtMs = expiresAtMs;
        }
    }

    private static final boolean COLD_SWEAT_LOADED = ModList.get().isLoaded("cold_sweat");
    private static final boolean VIAL_MOD_LOADED = ModList.get().isLoaded("vialofrevival");
    private static final boolean HANDOVER_MOD_LOADED = ModList.get().isLoaded("handoveryouritems");

    private static final VoiceData DEFAULT_VOICE = new VoiceData("auto", 0.0f);
    private static final Map<UUID, VoiceData> playerVoices = new ConcurrentHashMap<>();
    private static final Map<UUID, Map<String, Long>> playerCooldowns = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, String> weatherStateByDim = new ConcurrentHashMap<>();
    private static final Map<Integer, String> raidStateById = new ConcurrentHashMap<>();
    private static final List<VialImpact> recentVialImpacts = new ArrayList<>();

    private static final ScheduledExecutorService REPLY_SCHEDULER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "Roselogues-ReplyScheduler");
        t.setDaemon(true);
        return t;
    });

    private static Field lootTableField = null;
    private static boolean lootFieldChecked = false;

    private static final Set<String> VALID_VOICES = Set.of(
            "auto", "harp", "flute", "guitar", "xylophone", "banjo", "bass"
    );

    private static final Set<String> ALLOWED_CLIENT_KEYS = Set.of(
            "hand", "drink", "thirst", "hunger",
            "darkness", "poison", "freeze", "warm_up",
            "heat", "cool_down", "stuck", "warden_darkness"
    );

    private static final Set<String> COMBAT_KEYS = Set.of(
            "totem_last", "totem_used", "low_hp", "call_help",
            "hurt", "fall", "fire", "drown",
            "explosion", "magic", "attack", "sniper_hit",
            "friendly_fire_attack", "friendly_fire_hurt",
            "victory", "boss_kill", "item_broken",
            "ally_death", "ally_kill", "vial_revive",
            "raid_start", "raid_victory", "raid_defeat"
    );
    private static final Set<String> CRITICAL_KEYS = Set.of(
            "totem_last", "totem_used", "low_hp", "call_help",
            "ally_death", "ally_kill", "vial_revive",
            "raid_start", "raid_victory", "raid_defeat"
    );

    private static final Map<String, String> REPLY_TRIGGERS = Map.of(
            "hurt", "reply_hurt",
            "low_hp", "reply_low_hp",
            "call_help", "reply_help",
            "rare_ore", "reply_rare_ore",
            "boss_kill", "reply_boss_kill",
            "totem_used", "reply_totem",
            "totem_last", "reply_totem",
            "handover_give", "reply_handover",
            "raid_start", "reply_raid_start",
            "raid_victory", "reply_raid_victory"
    );

    private static final Set<String> BAD_FOOD_IDS = Set.of(
            "minecraft:rotten_flesh", "minecraft:spider_eye",
            "minecraft:poisonous_potato", "minecraft:pufferfish",
            "minecraft:chicken", "minecraft:beef", "minecraft:porkchop",
            "minecraft:mutton", "minecraft:rabbit", "minecraft:cod", "minecraft:salmon"
    );
    private static boolean areAllies(Player a, Player b) {
        if (a == null || b == null || a.getUUID().equals(b.getUUID())) return false;
        if (a.isAlliedTo(b)) return true;
        return RoseloguesConfig.COMMON.treatAllPlayersAsAllies.get()
                && a.getTeam() == null
                && b.getTeam() == null;
    }

    private static boolean hasNearbyAlly(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        double radius = RoseloguesConfig.COMMON.hearRadius.get();
        double radiusSq = radius * radius;
        for (ServerPlayer other : level.players()) {
            if (other != player && other.isAlive() && !other.isCreative() && !other.isSpectator()
                    && !other.isUnderWater() && areAllies(player, other)
                    && player.distanceToSqr(other) <= radiusSq) {
                return true;
            }
        }
        return false;
    }

    private static void tryTriggerHelpOrSelf(ServerPlayer player, String fallbackKey) {
        if (player == null || !player.isAlive()) return;
        if (hasNearbyAlly(player)
                && RoseloguesConfig.COMMON.isTriggerEnabled("call_help")
                && isOffCooldown(player, "call_help", RoseloguesConfig.COMMON.getCooldownMs("call_help"))) {
            tryTriggerDialogue(player, "call_help");
            return;
        }
        tryTriggerDialogue(player, fallbackKey);
    }

    public static void updatePlayerVoice(ServerPlayer sender, String voiceType, float voicePitch) {
        if (sender == null || !canTrigger(sender, "voice_sync", 1000L)) return;
        String cleanType = (voiceType != null) ? voiceType.toLowerCase(Locale.ROOT).trim() : "auto";
        if (!VALID_VOICES.contains(cleanType)) cleanType = "auto";
        float cleanPitch = (Float.isNaN(voicePitch) || Float.isInfinite(voicePitch))
                ? 0.0f
                : Math.max(0.0f, Math.min(1.5f, voicePitch));
        playerVoices.put(sender.getUUID(), new VoiceData(cleanType, cleanPitch));
    }

    private static boolean hasUnopenedLootTable(RandomizableContainerBlockEntity container) {
        if (!lootFieldChecked) {
            lootFieldChecked = true;
            try {
                lootTableField = ObfuscationReflectionHelper.findField(RandomizableContainerBlockEntity.class, "f_59605_");
            } catch (Exception ignored) {}
        }
        if (lootTableField != null) {
            try {
                return lootTableField.get(container) != null;
            } catch (Exception ignored) {}
        }
        return container.saveWithoutMetadata().contains("LootTable");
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
        Map<String, Long> map = playerCooldowns.computeIfAbsent(player.getUUID(), k -> new ConcurrentHashMap<>());
        map.put(category, System.currentTimeMillis() + cooldownMs);
    }

    public static boolean canTrigger(Player player, String category, long cooldownMs) {
        if (isOffCooldown(player, category, cooldownMs)) {
            commitCooldown(player, category, cooldownMs);
            return true;
        }
        return false;
    }

    public static void tryTriggerDialogue(ServerPlayer sender, String key) {
        if (sender == null || sender.isCreative() || sender.isSpectator() || sender.isUnderWater()) return;
        boolean isTotem = "totem_used".equals(key) || "totem_last".equals(key);
        if (!isTotem && (!sender.isAlive() || sender.isDeadOrDying())) return;

        long personalCd = RoseloguesConfig.COMMON.getCooldownMs(key);
        if (!isOffCooldown(sender, key, personalCd)) return;

        boolean isReply = key.startsWith("reply_");
        long globalReplyCd = RoseloguesConfig.COMMON.globalReplyCooldownMs.get();
        if (isReply && !isOffCooldown(sender, "global_reply", globalReplyCd)) return;

        double chance = RoseloguesConfig.COMMON.getChance(key);
        if (chance <= 0.0 || (chance < 1.0 && ThreadLocalRandom.current().nextDouble() >= chance)) return;

        boolean isCombat = COMBAT_KEYS.contains(key);
        String globalChannel = isCombat ? "global_combat" : "global_peace";
        long globalCd = isCombat
                ? RoseloguesConfig.COMMON.globalCombatCooldownMs.get()
                : RoseloguesConfig.COMMON.globalPeaceCooldownMs.get();
        boolean isCritical = CRITICAL_KEYS.contains(key);

        if (!isCritical && !isOffCooldown(sender, globalChannel, globalCd)) return;

        commitCooldown(sender, key, personalCd);
        if (isReply) {
            commitCooldown(sender, "global_reply", globalReplyCd);
        }
        if (!isCritical) {
            commitCooldown(sender, globalChannel, globalCd);
        }

        ServerLevel level = sender.serverLevel();
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) return;

        double radius = RoseloguesConfig.COMMON.hearRadius.get();
        double radiusSq = radius * radius;
        VoiceData voice = playerVoices.getOrDefault(sender.getUUID(), DEFAULT_VOICE);
        int phraseIndex = ThreadLocalRandom.current().nextInt(10000);

        ServerBroadcastPacket packet = new ServerBroadcastPacket(
                key, sender.getUUID(), voice.voiceType, voice.voicePitch, phraseIndex
        );

        List<ServerPlayer> nearbyAllies = null;
        String replyKey = RoseloguesConfig.COMMON.enableMultiplayerReplies.get() ? REPLY_TRIGGERS.get(key) : null;

        for (ServerPlayer p : players) {
            if (Math.abs(p.getX() - sender.getX()) > radius || Math.abs(p.getZ() - sender.getZ()) > radius) continue;
            if (radiusSq >= p.distanceToSqr(sender)) {
                ModNetwork.sendToPlayer(p, packet);
                if (replyKey != null && p != sender && p.isAlive() && !p.isCreative() && !p.isSpectator()
                        && !p.isUnderWater() && areAllies(sender, p)) {
                    if (nearbyAllies == null) nearbyAllies = new ArrayList<>();
                    nearbyAllies.add(p);
                }
            }
        }

        if (replyKey != null && nearbyAllies != null && !nearbyAllies.isEmpty()) {
            ServerPlayer responder = nearbyAllies.get(ThreadLocalRandom.current().nextInt(nearbyAllies.size()));
            scheduleDelayedDialogue(sender.getServer(), level, responder.getUUID(), sender.getUUID(), replyKey, radiusSq);
        }
    }

    private static void scheduleDelayedDialogue(MinecraftServer server, ServerLevel level, UUID responderUuid, UUID targetUuid, String key, double maxDistSq) {
        if (server == null) return;
        int minDelay = RoseloguesConfig.COMMON.replyDelayMinMs.get();
        int maxDelay = Math.max(minDelay, RoseloguesConfig.COMMON.replyDelayMaxMs.get());
        long delayMs = (minDelay == maxDelay) ? minDelay : ThreadLocalRandom.current().nextLong(minDelay, maxDelay + 1L);

        REPLY_SCHEDULER.schedule(() -> server.execute(() -> {
            ServerPlayer responder = level.getServer().getPlayerList().getPlayer(responderUuid);
            if (responder == null || !responder.isAlive() || responder.isDeadOrDying() || responder.level() != level) return;
            if (targetUuid != null) {
                ServerPlayer target = level.getServer().getPlayerList().getPlayer(targetUuid);
                if (target == null || !target.isAlive() || target.isDeadOrDying()
                        || target.level() != level || responder.distanceToSqr(target) > maxDistSq) return;
            }
            tryTriggerDialogue(responder, key);
        }), delayMs, TimeUnit.MILLISECONDS);
    }

    public static void handleClientRequest(ServerPlayer player, String key) {
        if (player == null || !ALLOWED_CLIENT_KEYS.contains(key)) return;
        if (!player.isAlive() || player.isDeadOrDying() || player.isCreative() || player.isSpectator() || player.isUnderWater()) return;
        if (!canTrigger(player, "net_say_rate", 500L)) return;

        if ("hunger".equals(key) && player.getFoodData().getFoodLevel() > 6) return;
        if ("warden_darkness".equals(key) && !player.hasEffect(MobEffects.DARKNESS)) return;
        if ("poison".equals(key) && !player.hasEffect(MobEffects.POISON) && !player.hasEffect(MobEffects.WITHER)) return;
        if ("stuck".equals(key)) {
            BlockState state = player.level().getBlockState(player.blockPosition());
            if (!state.is(Blocks.COBWEB) && !state.is(Blocks.SWEET_BERRY_BUSH)) return;
        }
        if ("freeze".equals(key) && !COLD_SWEAT_LOADED && player.getTicksFrozen() <= 0) return;
        if ("darkness".equals(key)) {
            ServerLevel lvl = player.serverLevel();
            if (lvl.dimensionType().hasCeiling() || lvl.dimensionType().hasFixedTime()) return;
            if (player.hasEffect(MobEffects.NIGHT_VISION)) return;
            BlockPos pos = player.blockPosition();
            if (lvl.getBrightness(LightLayer.BLOCK, pos) > 4) return;
        }

        tryTriggerDialogue(player, key);
    }
    private static int countServerTotems(Player player) {
        int total = 0;
        for (int i = 0; player.getInventory().getContainerSize() > i; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(Items.TOTEM_OF_UNDYING)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static int countItemInInventory(Player player, Item item) {
        int total = 0;
        for (int i = 0; player.getInventory().getContainerSize() > i; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.getItem() == item) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static boolean isBadFood(ItemStack stack, Player player) {
        if (stack.isEmpty()) return false;
        ResourceLocation regName = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (regName != null) {
            String id = regName.toString();
            if (BAD_FOOD_IDS.contains(id) || id.contains("raw_") || id.contains("rotten")) {
                return true;
            }
        }
        try {
            FoodProperties props = stack.getFoodProperties(player);
            if (props != null) {
                for (var pair : props.getEffects()) {
                    MobEffectInstance inst = pair.getFirst();
                    if (inst != null && !inst.getEffect().isBeneficial()) {
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerHandOverInteract(PlayerInteractEvent.EntityInteract event) {
        if (!HANDOVER_MOD_LOADED || event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof ServerPlayer giver)) return;
        if (!(event.getTarget() instanceof ServerPlayer receiver)) return;
        if (giver.getUUID().equals(receiver.getUUID())) return;
        if (giver.isCreative() || giver.isSpectator() || receiver.isSpectator()) return;

        InteractionHand hand = event.getHand();
        ItemStack beforeStack = giver.getItemInHand(hand);
        if (beforeStack.isEmpty()) return;

        Item itemType = beforeStack.getItem();
        int beforeGiverCount = beforeStack.getCount();
        int beforeReceiverCount = countItemInInventory(receiver, itemType);

        MinecraftServer server = giver.getServer();
        if (server != null) {
            server.execute(() -> {
                if (!giver.isAlive() || !receiver.isAlive()) return;
                ItemStack afterStack = giver.getItemInHand(hand);
                int afterGiverCount = (afterStack.getItem() == itemType) ? afterStack.getCount() : 0;
                int afterReceiverCount = countItemInInventory(receiver, itemType);
                if (afterGiverCount < beforeGiverCount && afterReceiverCount > beforeReceiverCount) {
                    tryTriggerDialogue(giver, "handover_give");
                }
            });
        }
    }

    @SubscribeEvent
    public static void onVialEntityLeave(EntityLeaveLevelEvent event) {
        if (!VIAL_MOD_LOADED || event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof Projectile proj)) return;
        if (!(proj.getOwner() instanceof ServerPlayer thrower)) return;

        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(proj.getType());
        if (entityId != null && "vialofrevival".equals(entityId.getNamespace())) {
            long now = System.currentTimeMillis();
            VialImpact impact = new VialImpact(
                    thrower.getUUID(),
                    event.getLevel().dimension().location(),
                    proj.getX(), proj.getY(), proj.getZ(),
                    now + 1500L
            );
            synchronized (recentVialImpacts) {
                recentVialImpacts.removeIf(v -> now >= v.expiresAtMs);
                recentVialImpacts.add(impact);
            }
            MinecraftServer server = thrower.getServer();
            if (server != null) {
                REPLY_SCHEDULER.schedule(() -> server.execute(() -> {
                    if (!impact.revivedSomeone) {
                        ServerPlayer p = server.getPlayerList().getPlayer(impact.throwerUuid);
                        if (p != null && p.isAlive()) {
                            tryTriggerDialogue(p, "vial_miss");
                        }
                    }
                }), 400L, TimeUnit.MILLISECONDS);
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
            for (int i = recentVialImpacts.size() - 1; i >= 0; i--) {
                VialImpact impact = recentVialImpacts.get(i);
                if (!impact.dim.equals(dim)) continue;
                if (impact.throwerUuid.equals(revived.getUUID())) continue;
                double dx = revived.getX() - impact.x;
                double dy = revived.getY() - impact.y;
                double dz = revived.getZ() - impact.z;
                if (dx * dx + dy * dy + dz * dz <= 256.0) {
                    impact.revivedSomeone = true;
                    reviverUuid = impact.throwerUuid;
                    recentVialImpacts.remove(i);
                    break;
                }
            }
        }

        if (reviverUuid != null && revived.getServer() != null) {
            ServerPlayer reviver = revived.getServer().getPlayerList().getPlayer(reviverUuid);
            if (reviver != null && reviver.isAlive() && reviver.level() == revived.level()) {
                tryTriggerDialogue(reviver, "vial_revive");
            }
        }
    }

    @SubscribeEvent
    public static void onFoodEaten(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative()) return;
        ItemStack item = event.getItem();
        if (!item.isEdible()) return;

        tryTriggerDialogue(player, isBadFood(item, player) ? "eat_bad" : "eat");
    }

    @SubscribeEvent
    public static void onItemBroken(PlayerDestroyItemEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative()) {
            if (event.getOriginal().isDamageableItem()) {
                tryTriggerDialogue(player, "item_broken");
            }
        }
    }

    @SubscribeEvent
    public static void onBlockBroken(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || player.isCreative()) return;
        var state = event.getState();
        if (state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE) || state.is(Blocks.ANCIENT_DEBRIS)) {
            tryTriggerDialogue(player, "rare_ore");
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) return;
        BlockEntity be = event.getLevel().getBlockEntity(event.getPos());
        if (be instanceof RandomizableContainerBlockEntity container && hasUnopenedLootTable(container)) {
            tryTriggerDialogue(player, "loot_chest");
        }
    }

    @SubscribeEvent
    public static void onItemFished(ItemFishedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative() && !player.isSpectator()) {
            if (!event.getDrops().isEmpty()) {
                tryTriggerDialogue(player, "fishing");
            }
        }
    }

    @SubscribeEvent
    public static void onAnimalTame(AnimalTameEvent event) {
        if (event.getTamer() instanceof ServerPlayer player && !player.isCreative()) {
            tryTriggerDialogue(player, "tame");
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) return;
        ResourceLocation toDim = event.getTo().location();
        if (toDim.equals(Level.NETHER.location())) {
            tryTriggerDialogue(player, "dimension_nether");
        } else if (toDim.equals(Level.END.location())) {
            tryTriggerDialogue(player, "dimension_end");
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Vec3 pos = event.getExplosion().getPosition();
        for (ServerPlayer p : level.players()) {
            if (!p.isCreative() && !p.isSpectator() && p.isAlive() && 196.0 >= p.distanceToSqr(pos)) {
                tryTriggerDialogue(p, "explosion");
            }
        }
    }
    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        long time = level.getGameTime();

        if (level.dimension().equals(Level.OVERWORLD) && time % 100 == 0) {
            String state = level.isThundering() ? "thunder" : (level.isRaining() ? "rain" : "clear");
            String prev = weatherStateByDim.put(level.dimension().location(), state);
            if (prev != null && !prev.equals(state) && !state.equals("clear")) {
                String key = state.equals("thunder") ? "weather_thunder" : "weather_rain";
                for (ServerPlayer p : level.players()) {
                    if (!p.isCreative() && !p.isSpectator() && p.isAlive() && level.canSeeSky(p.blockPosition())) {
                        tryTriggerDialogue(p, key);
                    }
                }
            }
        }

        if (time % 100 == 0 && !level.players().isEmpty()) {
            for (ServerPlayer p : level.players()) {
                if (p.isCreative() || p.isSpectator() || !p.isAlive()) continue;
                Raid raid = level.getRaidAt(p.blockPosition());
                if (raid == null) continue;

                String currentRaidState = raid.isVictory() ? "victory"
                        : (raid.isLoss() ? "defeat"
                        : (raid.isActive() ? "active" : null));
                if (currentRaidState == null) continue;

                String prevRaidState = raidStateById.put(raid.getId(), currentRaidState);
                if (!currentRaidState.equals(prevRaidState)) {
                    String triggerKey = switch (currentRaidState) {
                        case "victory" -> "raid_victory";
                        case "defeat" -> "raid_defeat";
                        default -> "raid_start";
                    };
                    tryTriggerDialogue(p, triggerKey);
                    if (currentRaidState.equals("victory") || currentRaidState.equals("defeat")) {
                        raidStateById.remove(raid.getId());
                    }
                    break;
                }
            }
        }

        if (time % 300 == 0 && RoseloguesConfig.COMMON.isTriggerEnabled("idle_chat")) {
            List<ServerPlayer> players = level.players();
            if (players.size() >= 2) {
                double radius = RoseloguesConfig.COMMON.hearRadius.get();
                double radiusSq = radius * radius;
                ServerPlayer speaker = players.get(ThreadLocalRandom.current().nextInt(players.size()));
                if (!speaker.isCreative() && !speaker.isSpectator() && !speaker.isUnderWater() && speaker.isAlive()) {
                    boolean hasAllyNearby = false;
                    for (ServerPlayer other : players) {
                        if (other != speaker && other.isAlive() && !other.isSpectator()
                                && areAllies(speaker, other) && speaker.distanceToSqr(other) <= radiusSq) {
                            hasAllyNearby = true;
                            break;
                        }
                    }
                    if (hasAllyNearby) {
                        AABB box = new AABB(speaker.getX() - 12, speaker.getY() - 6, speaker.getZ() - 12,
                                speaker.getX() + 12, speaker.getY() + 6, speaker.getZ() + 12);
                        Monster threat = level.getNearestEntity(Monster.class, TargetingConditions.forNonCombat().ignoreLineOfSight(),
                                speaker, speaker.getX(), speaker.getY(), speaker.getZ(), box);
                        if (threat == null) {
                            tryTriggerDialogue(speaker, "idle_chat");
                        }
                    }
                }
            }
        }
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
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.isCanceled()) return;
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        String dmgType = source.getMsgId();

        ServerPlayer attackerPlayer = (source.getEntity() instanceof ServerPlayer sp) ? sp : null;
        boolean isFriendlyFire = (target instanceof ServerPlayer tp && attackerPlayer != null
                && !attackerPlayer.getUUID().equals(tp.getUUID()) && areAllies(attackerPlayer, tp));

        if (target instanceof ServerPlayer player && !player.isCreative() && player.isAlive()) {
            float remHp = player.getHealth() - event.getAmount();
            if (remHp <= 0.0f) return;

            if (isFriendlyFire && event.getAmount() >= 1.0f) {
                tryTriggerDialogue(player, "friendly_fire_hurt");
            } else if (!dmgType.contains("explosion") && !dmgType.equals("fireworks")) {
                boolean isEnv = dmgType.equals("fall") || dmgType.equals("inFire") || dmgType.equals("onFire")
                        || dmgType.equals("lava") || dmgType.equals("drown") || dmgType.equals("inWall")
                        || dmgType.contains("cold") || dmgType.contains("hot");
                if (isEnv || !player.isBlocking()) {
                    boolean isCombatOrFall = source.getEntity() != null || dmgType.equals("arrow")
                            || dmgType.equals("trident") || dmgType.equals("fireball")
                            || dmgType.equals("mob_projectile") || dmgType.equals("fall");

                    if (6.0f >= remHp && isCombatOrFall) {
                        tryTriggerHelpOrSelf(player, "low_hp");
                    } else if (dmgType.contains("cold") || dmgType.equals("freeze")) {
                        tryTriggerDialogue(player, "freeze");
                    } else if (dmgType.contains("hot")) {
                        tryTriggerDialogue(player, "heat");
                    } else if ((dmgType.equals("fall") || dmgType.equals("stalagmite") || dmgType.equals("flyIntoWall")) && event.getAmount() >= 3.0f) {
                        tryTriggerDialogue(player, "fall");
                    } else if (dmgType.equals("inFire") || dmgType.equals("onFire") || dmgType.equals("lava") || dmgType.equals("hotFloor")) {
                        tryTriggerDialogue(player, "fire");
                    } else if (dmgType.equals("drown") || dmgType.equals("inWall")) {
                        tryTriggerDialogue(player, "drown");
                    } else if ((dmgType.equals("magic") || dmgType.equals("indirectMagic") || dmgType.equals("wither") || dmgType.equals("thorns")) && event.getAmount() >= 2.0f) {
                        tryTriggerDialogue(player, "magic");
                    } else if ((source.getEntity() != null || dmgType.equals("arrow") || dmgType.equals("trident") || dmgType.equals("fireball") || dmgType.equals("mob_projectile")) && event.getAmount() >= 2.0f) {
                        tryTriggerDialogue(player, "hurt");
                    }
                }
            }
        }

        if (attackerPlayer != null && !attackerPlayer.isCreative() && attackerPlayer.isAlive() && event.getAmount() >= 1.0f) {
            if (attackerPlayer.getUUID().equals(target.getUUID())) return;
            if (isFriendlyFire) {
                double radius = RoseloguesConfig.COMMON.hearRadius.get();
                scheduleDelayedDialogue(attackerPlayer.getServer(), attackerPlayer.serverLevel(),
                        attackerPlayer.getUUID(), target.getUUID(), "friendly_fire_attack", radius * radius);
                return;
            }
            if (event.getAmount() < 2.0f) return;

            double distSq = attackerPlayer.distanceToSqr(target);
            boolean isRanged = dmgType.equals("arrow") || dmgType.equals("trident") || source.getDirectEntity() != attackerPlayer;
            if (isRanged && distSq >= 625.0) {
                tryTriggerDialogue(attackerPlayer, "sniper_hit");
                return;
            }
            boolean isEnemy = target instanceof Monster || target instanceof Player;
            boolean isAggro = target instanceof Monster m && m.getTarget() != null && m.getTarget().getUUID().equals(attackerPlayer.getUUID());
            if (isEnemy || isAggro) {
                tryTriggerDialogue(attackerPlayer, "attack");
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        LivingEntity victim = event.getEntity();
        ServerPlayer killer = (event.getSource().getEntity() instanceof ServerPlayer sp) ? sp : null;

        if (victim instanceof ServerPlayer deadPlayer && deadPlayer.level() instanceof ServerLevel level) {
            double radius = RoseloguesConfig.COMMON.hearRadius.get();
            double radiusSq = radius * radius;
            ServerPlayer closestAlly = null;
            double bestDistSq = radiusSq;
            for (ServerPlayer p : level.players()) {
                if (p != deadPlayer && p != killer && p.isAlive() && !p.isCreative() && !p.isSpectator()
                        && !p.isUnderWater() && areAllies(deadPlayer, p)) {
                    double dSq = p.distanceToSqr(deadPlayer);
                    if (dSq <= bestDistSq) {
                        bestDistSq = dSq;
                        closestAlly = p;
                    }
                }
            }
            if (closestAlly != null) {
                scheduleDelayedDialogue(level.getServer(), level, closestAlly.getUUID(), null, "ally_death", radiusSq);
            }
        }

        if (killer == null || killer.isCreative() || !killer.isAlive()) return;
        if (killer.getUUID().equals(victim.getUUID())) return;

        ResourceLocation regName = ForgeRegistries.ENTITY_TYPES.getKey(victim.getType());
        String victimId = regName != null ? regName.toString() : "";
        boolean isBoss = RoseloguesConfig.COMMON.isBossEntity(victimId)
                || (victim.getMaxHealth() >= 100.0f && victim instanceof Monster);
        if (isBoss) {
            tryTriggerDialogue(killer, "boss_kill");
            return;
        }

        if (victim instanceof Player deadTarget) {
            tryTriggerDialogue(killer, areAllies(killer, deadTarget) ? "ally_kill" : "victory");
            return;
        }

        if (!(victim instanceof Monster)) {
            return;
        }

        UUID vUuid = victim.getUUID();
        UUID kUuid = killer.getUUID();
        AABB box = new AABB(killer.getX() - 12, killer.getY() - 6, killer.getZ() - 12,
                killer.getX() + 12, killer.getY() + 6, killer.getZ() + 12);
        List<Monster> nearbyMonsters = killer.level().getEntitiesOfClass(Monster.class, box);
        for (Monster m : nearbyMonsters) {
            if (m.isAlive() && !m.getUUID().equals(vUuid) && m.getTarget() != null && m.getTarget().getUUID().equals(kUuid)) {
                return;
            }
        }
        tryTriggerDialogue(killer, "victory");
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID uuid = event.getEntity().getUUID();
        playerCooldowns.remove(uuid);
        playerVoices.remove(uuid);
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        playerCooldowns.clear();
        playerVoices.clear();
        weatherStateByDim.clear();
        raidStateById.clear();
        synchronized (recentVialImpacts) {
            recentVialImpacts.clear();
        }
    }
}
