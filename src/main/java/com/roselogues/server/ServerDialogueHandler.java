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
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

@Mod.EventBusSubscriber(modid = RoseloguesMod.MOD_ID)
public class ServerDialogueHandler {

    private static final Map<UUID, Map<String, Long>> playerCooldowns = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, String> weatherStateByDim = new ConcurrentHashMap<>();

    private static Field lootTableField = null;
    private static boolean lootFieldChecked = false;

    private static final Map<String, Long> ALLOWED_CLIENT_KEYS = Map.ofEntries(
            Map.entry("hand", 15000L),
            Map.entry("drink", 45000L),
            Map.entry("thirst", 150000L),
            Map.entry("hunger", 150000L),
            Map.entry("darkness", 200000L),
            Map.entry("poison", 90000L),
            Map.entry("freeze", 110000L),
            Map.entry("warm_up", 110000L),
            Map.entry("heat", 110000L),
            Map.entry("cool_down", 110000L),
            Map.entry("stuck", 55000L),
            Map.entry("warden_darkness", 110000L)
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
        Map<String, Long> map = playerCooldowns.computeIfAbsent(player.getUUID(), k -> new ConcurrentHashMap<>());
        long now = System.currentTimeMillis();
        Long until = map.get(category);
        if (until == null || now >= until) {
            map.put(category, now + cooldownMs);
            return true;
        }
        return false;
    }

    public static void broadcastDialogue(ServerPlayer sender, String key) {
        if (sender == null || sender.isCreative() || sender.isSpectator()) return;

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

        ServerBroadcastPacket packet = new ServerBroadcastPacket(key, sender.getName().getString(), sender.getUUID());
        for (ServerPlayer p : players) {
            if (Math.abs(p.getX() - sender.getX()) > radius || Math.abs(p.getZ() - sender.getZ()) > radius) continue;
            if (radiusSq >= p.distanceToSqr(sender)) {
                ModNetwork.sendToPlayer(p, packet);
            }
        }
    }

    public static void handleClientRequest(ServerPlayer player, String key) {
        Long minCd = ALLOWED_CLIENT_KEYS.get(key);
        if (minCd != null && canTrigger(player, "client_" + key, minCd)) {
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
            if (canTrigger(player, "eat_bad", 30000L)) {
                broadcastDialogue(player, "eat_bad");
            }
        } else if (RoseloguesConfig.COMMON.chanceEat.get() > ThreadLocalRandom.current().nextDouble() && canTrigger(player, "eat", 45000L)) {
            broadcastDialogue(player, "eat");
        }
    }
    @SubscribeEvent
    public static void onItemBroken(PlayerDestroyItemEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative()) {
            if (event.getOriginal().isDamageableItem() && canTrigger(player, "item_broken", 30000L)) {
                broadcastDialogue(player, "item_broken");
            }
        }
    }

    @SubscribeEvent
    public static void onBlockBroken(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || player.isCreative()) return;
        var state = event.getState();
        if (state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE) || state.is(Blocks.ANCIENT_DEBRIS)) {
            if (RoseloguesConfig.COMMON.chanceRareOre.get() > ThreadLocalRandom.current().nextDouble() && canTrigger(player, "rare_ore", 120000L)) {
                broadcastDialogue(player, "rare_ore");
            }
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) return;
        BlockEntity be = event.getLevel().getBlockEntity(event.getPos());
        if (be instanceof RandomizableContainerBlockEntity container && hasUnopenedLootTable(container)) {
            if (RoseloguesConfig.COMMON.chanceLootChest.get() > ThreadLocalRandom.current().nextDouble() && canTrigger(player, "loot_chest", 90000L)) {
                broadcastDialogue(player, "loot_chest");
            }
        }
    }

    @SubscribeEvent
    public static void onItemFished(ItemFishedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative() && !player.isSpectator()) {
            if (!event.getDrops().isEmpty() && RoseloguesConfig.COMMON.chanceFishing.get() > ThreadLocalRandom.current().nextDouble() && canTrigger(player, "fishing", 45000L)) {
                broadcastDialogue(player, "fishing");
            }
        }
    }

    @SubscribeEvent
    public static void onAnimalTame(AnimalTameEvent event) {
        if (event.getTamer() instanceof ServerPlayer player && !player.isCreative()) {
            if (canTrigger(player, "tame", 45000L)) {
                broadcastDialogue(player, "tame");
            }
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) return;
        ResourceLocation toDim = event.getTo().location();
        if (toDim.equals(Level.NETHER.location())) {
            if (canTrigger(player, "dimension_nether", 240000L)) broadcastDialogue(player, "dimension_nether");
        } else if (toDim.equals(Level.END.location())) {
            if (canTrigger(player, "dimension_end", 240000L)) broadcastDialogue(player, "dimension_end");
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Vec3 pos = event.getExplosion().getPosition();
        for (ServerPlayer p : level.players()) {
            if (!p.isCreative() && !p.isSpectator() && 196.0 >= p.distanceToSqr(pos) && canTrigger(p, "explosion", 30000L)) {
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
        double weatherChance = RoseloguesConfig.COMMON.chanceWeather.get();
        for (ServerPlayer p : level.players()) {
            if (!p.isCreative() && !p.isSpectator() && level.canSeeSky(p.blockPosition()) && weatherChance > ThreadLocalRandom.current().nextDouble() && canTrigger(p, key, 240000L)) {
                broadcastDialogue(p, key);
            }
        }
    }

    @SubscribeEvent
    public static void onTotemUsed(LivingUseTotemEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative() && canTrigger(player, "totem", 5000L)) {
            int remaining = countServerTotems(player) - 1;
            broadcastDialogue(player, remaining == 1 ? "totem_last" : "totem_used");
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

            if (remHp > 0 && 6.0f >= remHp && isCombatOrFall && RoseloguesConfig.COMMON.chanceLowHp.get() > ThreadLocalRandom.current().nextDouble() && canTrigger(player, "low_hp", 90000L)) {
                broadcastDialogue(player, "low_hp");
            } else if ((dmgType.contains("cold") || dmgType.equals("freeze")) && canTrigger(player, "client_freeze", 110000L)) {
                broadcastDialogue(player, "freeze");
            } else if (dmgType.contains("hot") && canTrigger(player, "client_heat", 110000L)) {
                broadcastDialogue(player, "heat");
            } else if ((dmgType.equals("fall") || dmgType.equals("stalagmite") || dmgType.equals("flyIntoWall")) && event.getAmount() >= 3.0f && canTrigger(player, "fall", 30000L)) {
                broadcastDialogue(player, "fall");
            } else if ((dmgType.equals("inFire") || dmgType.equals("onFire") || dmgType.equals("lava") || dmgType.equals("hotFloor")) && canTrigger(player, "fire", 35000L)) {
                broadcastDialogue(player, "fire");
            } else if ((dmgType.equals("drown") || dmgType.equals("inWall")) && canTrigger(player, "drown", 35000L)) {
                broadcastDialogue(player, "drown");
            } else if ((dmgType.equals("magic") || dmgType.equals("indirectMagic") || dmgType.equals("wither") || dmgType.equals("thorns")) && event.getAmount() >= 2.0f && canTrigger(player, "magic", 35000L)) {
                broadcastDialogue(player, "magic");
            } else if ((source.getEntity() != null || dmgType.equals("arrow") || dmgType.equals("trident") || dmgType.equals("fireball") || dmgType.equals("mob_projectile")) && event.getAmount() >= 2.0f && canTrigger(player, "hurt", 20000L)) {
                broadcastDialogue(player, "hurt");
            }
        }

        if (source.getEntity() instanceof ServerPlayer attacker && !attacker.isCreative() && event.getAmount() >= 2.0f) {
            double distSq = attacker.distanceToSqr(target);
            boolean isRanged = dmgType.equals("arrow") || dmgType.equals("trident") || source.getDirectEntity() != attacker;
            if (isRanged && distSq >= 625.0 && RoseloguesConfig.COMMON.chanceSniperHit.get() > ThreadLocalRandom.current().nextDouble() && canTrigger(attacker, "sniper_hit", 45000L)) {
                broadcastDialogue(attacker, "sniper_hit");
                return;
            }
            boolean isEnemy = target instanceof Monster || target instanceof Player;
            boolean isAggro = target instanceof Monster m && m.getTarget() != null && m.getTarget().getUUID().equals(attacker.getUUID());
            if ((isEnemy || isAggro) && RoseloguesConfig.COMMON.chanceAttack.get() > ThreadLocalRandom.current().nextDouble() && canTrigger(attacker, "attack", 30000L)) {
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
        if (isBoss && canTrigger(killer, "boss_kill", 60000L)) {
            broadcastDialogue(killer, "boss_kill");
            return;
        }

        if (!(victim instanceof Monster || victim instanceof Player) || ThreadLocalRandom.current().nextDouble() >= RoseloguesConfig.COMMON.chanceVictory.get() || !canTrigger(killer, "victory", 60000L)) {
            return;
        }

        UUID vUuid = victim.getUUID();
        UUID kUuid = killer.getUUID();
        AABB box = new AABB(killer.getX() - 10, killer.getY() - 5, killer.getZ() - 10, killer.getX() + 10, killer.getY() + 5, killer.getZ() + 10);
        Monster otherAggro = killer.level().getNearestEntity(
                Monster.class,
                TargetingConditions.forNonCombat().ignoreLineOfSight(),
                killer,
                killer.getX(), killer.getY(), killer.getZ(),
                box
        );
        if (otherAggro != null && !otherAggro.getUUID().equals(vUuid) && otherAggro.getTarget() != null && otherAggro.getTarget().getUUID().equals(kUuid)) {
            return;
        }
        broadcastDialogue(killer, "victory");
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        playerCooldowns.remove(event.getEntity().getUUID());
    }
}
