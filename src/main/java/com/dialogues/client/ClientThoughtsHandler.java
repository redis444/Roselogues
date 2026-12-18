package com.dialogues.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.dialogues.DialoguesMod;
import com.dialogues.config.DialoguesConfig;
import com.dialogues.network.ModNetwork;
import com.dialogues.network.ThoughtRequestPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import org.lwjgl.glfw.GLFW;

import java.util.UUID;

@EventBusSubscriber(modid = DialoguesMod.MOD_ID, value = Dist.CLIENT)
public class ClientThoughtsHandler {

    public static final KeyMapping THOUGHT_KEY = new KeyMapping(
            "key.dialogues.thought",
            KeyConflictContext.UNIVERSAL,
            InputConstants.Type.MOUSE,
            GLFW.GLFW_MOUSE_BUTTON_MIDDLE,
            "key.categories.dialogues"
    );

    private static long lastCombatActionMs = 0L;
    private static long lastRequestMs = 0L;

    @EventBusSubscriber(modid = DialoguesMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(THOUGHT_KEY);
        }
    }

    public static void markCombat() {
        lastCombatActionMs = System.currentTimeMillis();
    }

    private static long lastDangerCheckMs = 0L;
    private static boolean cachedHostileNear = false;

    public static boolean canUseThoughts(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return false;
        if (mc.player.isCreative() || mc.player.isSpectator() || !mc.player.isAlive()) return false;
        long now = System.currentTimeMillis();
        if ((now - lastRequestMs) < 5000L) return false;
        if (!ClientDialogueHandler.activeDialogues.isEmpty()) return false;
        if (mc.player.hurtTime > 0 || (now - lastCombatActionMs) < 5000L) return false;
        if ((now - lastDangerCheckMs) >= 250L) {
            lastDangerCheckMs = now;
            boolean danger = false;
            AABB box = mc.player.getBoundingBox().inflate(7.0, 4.0, 7.0);
            for (Monster m : mc.level.getEntitiesOfClass(Monster.class, box)) {
                if (m.isAlive() && m.getTarget() == mc.player) { danger = true; break; }
            }
            cachedHostileNear = danger;
        }
        return !cachedHostileNear;
    }

    public static Entity getLookedAtEntity(Minecraft mc) {
        if (mc == null || mc.player == null) return null;
        if (mc.hitResult == null && mc.gameRenderer != null) mc.gameRenderer.pick(1.0F);
        if (!(mc.hitResult instanceof EntityHitResult ehr)) return null;
        Entity target = ehr.getEntity();
        if (target == null || !target.isAlive() || target == mc.player) return null;
        if (target.distanceToSqr(mc.player) > 25.0) return null;
        return target;
    }

    public static String classifyEntity(Entity target) {
        if (target instanceof Player) return "thought_ally";
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (DialoguesConfig.COMMON.isBossEntity(id) || (target instanceof LivingEntity le && le.getMaxHealth() >= 100.0f && target instanceof Monster)) {
            return "thought_boss";
        }
        return (target instanceof Monster) ? "thought_hostile" : "thought_passive";
    }

    public static String classifyItem(ItemStack stack) {
        if (stack.isEmpty()) return "thought_item";
        var item = stack.getItem();
        if (item instanceof SwordItem || item instanceof BowItem || item instanceof CrossbowItem || item instanceof TridentItem) return "thought_weapon";
        if (item instanceof ArmorItem || item instanceof ShieldItem) return "thought_armor";
        if (stack.has(DataComponents.FOOD) || item.getUseAnimation(stack) == UseAnim.DRINK) return "thought_food";
        if (item instanceof DiggerItem) return "thought_tool";
        return "thought_item";
    }

    private static void sendThought(String category, ResourceLocation id, UUID allyUuid) {
        lastRequestMs = System.currentTimeMillis();
        ModNetwork.sendToServer(new ThoughtRequestPacket(category, id, allyUuid));
    }

    private static boolean tryInspectWorldEntity(Minecraft mc) {
        if (mc == null || mc.screen != null) return false;
        Entity target = getLookedAtEntity(mc);
        if (target == null || !canUseThoughts(mc)) return false;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        UUID ally = (target instanceof Player p) ? p.getUUID() : null;
        sendThought(classifyEntity(target), id, ally);
        return true;
    }

    @SubscribeEvent
    public static void onClientAttack(AttackEntityEvent event) {
        if (event.getEntity() == Minecraft.getInstance().player) markCombat();
    }

    @SubscribeEvent
    public static void onWorldMousePre(InputEvent.MouseButton.Pre event) {
        if (event.getAction() == GLFW.GLFW_PRESS && THOUGHT_KEY.matchesMouse(event.getButton())) {
            if (tryInspectWorldEntity(Minecraft.getInstance())) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onWorldKey(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS && THOUGHT_KEY.matches(event.getKey(), event.getScanCode())) {
            tryInspectWorldEntity(Minecraft.getInstance());
        }
    }

    private static InputConstants.Key cachedKeyRef = null;
    private static Component cachedReadyComp = null;
    private static Component cachedBlockedComp = null;

    public static Component getCachedHintComponent(boolean ready) {
        InputConstants.Key cur = THOUGHT_KEY.getKey();
        if (cachedReadyComp == null || cachedBlockedComp == null || !cur.equals(cachedKeyRef)) {
            cachedKeyRef = cur;
            Component keyName = THOUGHT_KEY.getTranslatedKeyMessage();
            cachedReadyComp = Component.literal("[").append(keyName).append("] ")
                    .append(Component.translatable("dialogues.thoughts.label")).withStyle(ChatFormatting.GRAY);
            cachedBlockedComp = Component.literal("\u2716 [").append(keyName).append("] ")
                    .append(Component.translatable("dialogues.thoughts.label")).withStyle(ChatFormatting.DARK_GRAY);
        }
        return ready ? cachedReadyComp : cachedBlockedComp;
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || event.getEntity() != mc.player || event.getItemStack().isEmpty()) return;
        if (!(mc.screen instanceof AbstractContainerScreen<?>)) return;
        event.getToolTip().add(getCachedHintComponent(canUseThoughts(mc)));
    }

    @SubscribeEvent
    public static void onScreenMousePre(ScreenEvent.MouseButtonPressed.Pre event) {
        if (THOUGHT_KEY.matchesMouse(event.getButton()) && tryInspectHoveredSlot(event.getScreen())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onScreenKeyPre(ScreenEvent.KeyPressed.Pre event) {
        if (THOUGHT_KEY.matches(event.getKeyCode(), event.getScanCode()) && tryInspectHoveredSlot(event.getScreen())) {
            event.setCanceled(true);
        }
    }

    private static boolean tryInspectHoveredSlot(net.minecraft.client.gui.screens.Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?> container)) return false;
        Minecraft mc = Minecraft.getInstance();
        if (!container.getMenu().getCarried().isEmpty()) return false;
        Slot slot = container.getSlotUnderMouse();
        if (slot == null || !slot.hasItem() || !canUseThoughts(mc)) return false;
        ItemStack stack = slot.getItem();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        sendThought(classifyItem(stack), id, null);
        return true;
    }
}