package com.roselogues.server;

import com.roselogues.RoseloguesMod;
import com.roselogues.config.RoseloguesConfig;
import com.roselogues.network.ModNetwork;
import com.roselogues.network.ServerBroadcastPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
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
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

@Mod.EventBusSubscriber(modid = RoseloguesMod.MOD_ID)
public class ServerDialogueHandler {

    private record VoiceData(String voiceType, float voicePitch) {}

    private static final VoiceData DEFAULT_VOICE = new VoiceData("auto", 0.0f);
    private static final Map<UUID, VoiceData> playerVoices = new ConcurrentHashMap<>();
    private static final Map<UUID, Map<String, Long>> playerCooldowns = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, String> weatherStateByDim = new ConcurrentHashMap<>();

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
            "totem_last", "totem_used", "low_hp",
            "hurt", "fall", "fire", "drown",
            "explosion", "magic", "attack", "sniper_hit",
            "victory", "boss_kill", "item_broken"
    );

    private static final Set<String> CRITICAL_KEYS = Set.of(
            "totem_last", "totem_used", "low_hp"
    );
    private static final Set<String> BAD_FOOD_IDS = Set.of(
            "minecraft:rotten_flesh", "minecraft:spider_eye",
            "minecraft:poisonous_potato", "minecraft:pufferfish",
            "minecraft:chicken", "minecraft:beef", "minecraft:porkchop",
            "minecraft:mutton", "minecraft:rabbit", "minecraft:cod", "minecraft:salmon"
    );

    private static final Set<String> BOSS_IDS = Set.of(
            "minecraft:ender_dragon", "minecraft:wither",
            "minecraft:warden", "minecraft:elder_guardian"
    );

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

    public static boolean canTrigger(Player player, String category, long cooldownMs) {
        if (cooldownMs <= 0) return true;
        Map<String, Long> map = playerCooldowns.computeIfAbsent(player.getUUID(), k -> new ConcurrentHashMap<>());
        long now = System.currentTimeMillis();
        Long until = map.get(category);
        if (until == null || now >= until) {
            map.put(category, now + cooldownMs);
            return true;
        }
        return false;
    }

    public static boolean canTriggerEvent(Player player, String key) {
        return canTrigger(player, key, RoseloguesConfig.COMMON.getCooldownMs(key));
    }

    public static void broadcastDialogue(ServerPlayer sender, String key) {
        if (sender == null || sender.isCreative() || sender.isSpectator() || sender.isUnderWater()) return;

        double chance = RoseloguesConfig.COMMON.getChance(key);
        if (chance <= 0.0 || (chance < 1.0 && ThreadLocalRandom.current().nextDouble() >= chance)) return;

        boolean isCombat = COMBAT_KEYS.contains(key);
        String globalChannel = isCombat ? "global_combat" : "global_peace";
        long globalCd = isCombat
                ? RoseloguesConfig.COMMON.globalCombatCooldownMs.get()
                : RoseloguesConfig.COMMON.globalPeaceCooldownMs.get();

        if (!CRITICAL_KEYS.contains(key) && !canTrigger(sender, globalChannel, globalCd)) return;

        ServerLevel level = sender.serverLevel();
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) return;

        double radius = RoseloguesConfig.COMMON.hearRadius.get();
        double radiusSq = radius * radius;
        VoiceData voice = playerVoices.getOrDefault(sender.getUUID(), DEFAULT_VOICE);

        ServerBroadcastPacket packet = new ServerBroadcastPacket(
                key, sender.getName().getString(), sender.getUUID(), voice.voiceType, voice.voicePitch
        );
        for (ServerPlayer p : players) {
            if (Math.abs(p.getX() - sender.getX()) > radius || Math.abs(p.getZ() - sender.getZ()) > radius) continue;
            if (radiusSq >= p.distanceToSqr(sender)) {
                ModNetwork.sendToPlayer(p, packet);
            }
        }
    }
    public static void handleClientRequest(ServerPlayer player, String key) {
        if (player == null || !ALLOWED_CLIENT_KEYS.contains(key)) return;
        if (player.isCreative() || player.isSpectator() || player.isUnderWater()) return;

        if ("hunger".equals(key) && player.getFoodData().getFoodLevel() > 6) return;
        if ("warden_darkness".equals(key) && !player.hasEffect(MobEffects.DARKNESS)) return;
        if ("poison".equals(key) && !player.hasEffect(MobEffects.POISON)
                && !player.hasEffect(MobEffects.WITHER)) return;

        if (canTriggerEvent(player, key)) {
            broadcastDialogue(player, key);
        }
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

    private static boolean isBadFood(ItemStack stack) {
        if (stack.isEmpty()) return false;
        ResourceLocation regName = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (regName != null) {
            String id = regName.toString();
            if (BAD_FOOD_IDS.contains(id) || id.contains("raw_") || id.contains("rotten")) {
                return true;
            }
        }
        FoodProperties props = stack.getFoodProperties(null);
        if (props != null) {
            for (var pair : props.getEffects()) {
                MobEffectInstance inst = pair.getFirst();
                if (inst != null && !inst.getEffect().isBeneficial()) {
                    return true;
                }
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onFoodEaten(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative()) return;
        ItemStack item = event.getItem();
        if (!item.isEdible()) return;

        if (isBadFood(item)) {
            if (canTriggerEvent(player, "eat_bad")) broadcastDialogue(player, "eat_bad");
        } else if (canTriggerEvent(player, "eat")) {
            broadcastDialogue(player, "eat");
        }
    }

    @SubscribeEvent
    public static void onItemBroken(PlayerDestroyItemEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative()) {
            if (event.getOriginal().isDamageableItem() && canTriggerEvent(player, "item_broken")) {
                broadcastDialogue(player, "item_broken");
            }
        }
    }

    @SubscribeEvent
    public static void onBlockBroken(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || player.isCreative()) return;
        var state = event.getState();
        if (state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE) || state.is(Blocks.ANCIENT_DEBRIS)) {
            if (canTriggerEvent(player, "rare_ore")) broadcastDialogue(player, "rare_ore");
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) return;
        BlockEntity be = event.getLevel().getBlockEntity(event.getPos());
        if (be instanceof RandomizableContainerBlockEntity container && hasUnopenedLootTable(container)) {
            if (canTriggerEvent(player, "loot_chest")) broadcastDialogue(player, "loot_chest");
        }
    }

    @SubscribeEvent
    public static void onItemFished(ItemFishedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative() && !player.isSpectator()) {
            if (!event.getDrops().isEmpty() && canTriggerEvent(player, "fishing")) {
                broadcastDialogue(player, "fishing");
            }
        }
    }

    @SubscribeEvent
    public static void onAnimalTame(AnimalTameEvent event) {
        if (event.getTamer() instanceof ServerPlayer player && !player.isCreative()) {
            if (canTriggerEvent(player, "tame")) broadcastDialogue(player, "tame");
        }
    }
    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) return;
        ResourceLocation toDim = event.getTo().location();
        if (toDim.equals(Level.NETHER.location())) {
            if (canTriggerEvent(player, "dimension_nether")) broadcastDialogue(player, "dimension_nether");
        } else if (toDim.equals(Level.END.location())) {
            if (canTriggerEvent(player, "dimension_end")) broadcastDialogue(player, "dimension_end");
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Vec3 pos = event.getExplosion().getPosition();
        for (ServerPlayer p : level.players()) {
            if (!p.isCreative() && !p.isSpectator() && 196.0 >= p.distanceToSqr(pos) && canTriggerEvent(p, "explosion")) {
                broadcastDialogue(p, "explosion");
            }
        }
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        if (!level.dimension().equals(Level.OVERWORLD) || level.getGameTime() % 100 != 0) return;

        String state = level.isThundering() ? "thunder" : (level.isRaining() ? "rain" : "clear");
        String prev = weatherStateByDim.put(level.dimension().location(), state);
        if (prev == null || prev.equals(state) || state.equals("clear")) return;

        String key = state.equals("thunder") ? "weather_thunder" : "weather_rain";
        for (ServerPlayer p : level.players()) {
            if (!p.isCreative() && !p.isSpectator() && level.canSeeSky(p.blockPosition()) && canTriggerEvent(p, key)) {
                broadcastDialogue(p, key);
            }
        }
    }

    @SubscribeEvent
    public static void onTotemUsed(LivingUseTotemEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative()) {
            canTrigger(player, "totem_anti_dup", 200L);
            int remainingAfterUse = Math.max(0, countServerTotems(player) - 1);
            String key = (remainingAfterUse == 0) ? "totem_last" : "totem_used";
            if (canTriggerEvent(player, key)) {
                broadcastDialogue(player, key);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onInventoryTotemSaved(LivingDeathEvent event) {
        if (!event.isCanceled()) return;
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative()) {
            if (!canTrigger(player, "totem_anti_dup", 200L)) return;
            int remaining = countServerTotems(player);
            String key = (remaining == 0) ? "totem_last" : "totem_used";
            if (canTriggerEvent(player, key)) {
                broadcastDialogue(player, key);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        String dmgType = source.getMsgId();

        if (target instanceof ServerPlayer player && !player.isCreative()) {
            if (dmgType.contains("explosion") || dmgType.equals("fireworks")) return;
            boolean isEnv = dmgType.equals("fall") || dmgType.equals("inFire") || dmgType.equals("onFire")
                    || dmgType.equals("lava") || dmgType.equals("drown") || dmgType.equals("inWall")
                    || dmgType.contains("cold") || dmgType.contains("hot");
            if (!isEnv && player.isBlocking()) return;

            float remHp = player.getHealth() - event.getAmount();
            boolean isCombatOrFall = source.getEntity() != null || dmgType.equals("arrow")
                    || dmgType.equals("trident") || dmgType.equals("fireball")
                    || dmgType.equals("mob_projectile") || dmgType.equals("fall");

            if (remHp > 0 && 6.0f >= remHp && isCombatOrFall && canTriggerEvent(player, "low_hp")) {
                broadcastDialogue(player, "low_hp");
            } else if ((dmgType.contains("cold") || dmgType.equals("freeze")) && canTriggerEvent(player, "freeze")) {
                broadcastDialogue(player, "freeze");
            } else if (dmgType.contains("hot") && canTriggerEvent(player, "heat")) {
                broadcastDialogue(player, "heat");
            } else if ((dmgType.equals("fall") || dmgType.equals("stalagmite") || dmgType.equals("flyIntoWall")) && event.getAmount() >= 3.0f && canTriggerEvent(player, "fall")) {
                broadcastDialogue(player, "fall");
            } else if ((dmgType.equals("inFire") || dmgType.equals("onFire") || dmgType.equals("lava") || dmgType.equals("hotFloor")) && canTriggerEvent(player, "fire")) {
                broadcastDialogue(player, "fire");
            } else if ((dmgType.equals("drown") || dmgType.equals("inWall")) && canTriggerEvent(player, "drown")) {
                broadcastDialogue(player, "drown");
            } else if ((dmgType.equals("magic") || dmgType.equals("indirectMagic") || dmgType.equals("wither") || dmgType.equals("thorns")) && event.getAmount() >= 2.0f && canTriggerEvent(player, "magic")) {
                broadcastDialogue(player, "magic");
            } else if ((source.getEntity() != null || dmgType.equals("arrow") || dmgType.equals("trident") || dmgType.equals("fireball") || dmgType.equals("mob_projectile")) && event.getAmount() >= 2.0f && canTriggerEvent(player, "hurt")) {
                broadcastDialogue(player, "hurt");
            }
        }

        if (source.getEntity() instanceof ServerPlayer attacker && !attacker.isCreative() && event.getAmount() >= 2.0f) {
            double distSq = attacker.distanceToSqr(target);
            boolean isRanged = dmgType.equals("arrow") || dmgType.equals("trident") || source.getDirectEntity() != attacker;
            if (isRanged && distSq >= 625.0 && canTriggerEvent(attacker, "sniper_hit")) {
                broadcastDialogue(attacker, "sniper_hit");
                return;
            }
            boolean isEnemy = target instanceof Monster || target instanceof Player;
            boolean isAggro = target instanceof Monster m && m.getTarget() != null && m.getTarget().getUUID().equals(attacker.getUUID());
            if ((isEnemy || isAggro) && canTriggerEvent(attacker, "attack")) {
                broadcastDialogue(attacker, "attack");
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer) || killer.isCreative()) return;

        ResourceLocation regName = ForgeRegistries.ENTITY_TYPES.getKey(victim.getType());
        String victimId = regName != null ? regName.toString() : "";
        boolean isBoss = BOSS_IDS.contains(victimId) || (victim.getMaxHealth() >= 100.0f && victim instanceof Monster);
        if (isBoss && canTriggerEvent(killer, "boss_kill")) {
            broadcastDialogue(killer, "boss_kill");
            return;
        }

        if (!(victim instanceof Monster || victim instanceof Player) || !canTriggerEvent(killer, "victory")) {
            return;
        }

        UUID vUuid = victim.getUUID();
        UUID kUuid = killer.getUUID();
        AABB box = new AABB(killer.getX() - 10, killer.getY() - 5, killer.getZ() - 10, killer.getX() + 10, killer.getY() + 5, killer.getZ() + 10);
        Monster otherAggro = killer.level().getNearestEntity(Monster.class, TargetingConditions.forNonCombat().ignoreLineOfSight(), killer, killer.getX(), killer.getY(), killer.getZ(), box);
        if (otherAggro != null && !otherAggro.getUUID().equals(vUuid) && otherAggro.getTarget() != null && otherAggro.getTarget().getUUID().equals(kUuid)) {
            return;
        }
        broadcastDialogue(killer, "victory");
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID uuid = event.getEntity().getUUID();
        playerCooldowns.remove(uuid);
        playerVoices.remove(uuid);
    }
}
