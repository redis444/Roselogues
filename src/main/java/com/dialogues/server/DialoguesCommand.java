package com.dialogues.server;

import com.dialogues.DialoguesMod;
import com.dialogues.config.DialoguesConfig;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

@EventBusSubscriber(modid = DialoguesMod.MOD_ID)
public class DialoguesCommand {

    private static final SuggestionProvider<CommandSourceStack> CATEGORY_SUGGESTIONS = (ctx, builder) -> {
        Set<String> all = new LinkedHashSet<>(DialoguesConfig.ALL_TRIGGERS);
        all.add("thought_hostile");
        all.add("thought_passive");
        all.add("thought_boss");
        all.add("thought_ally");
        all.add("thought_weapon");
        all.add("thought_armor");
        all.add("thought_food");
        all.add("thought_tool");
        all.add("thought_item");
        all.add("reply_thought_ally");
        return SharedSuggestionProvider.suggest(all, builder);
    };

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("dialogues")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("say")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("category", StringArgumentType.word())
                                        .suggests(CATEGORY_SUGGESTIONS)
                                        .executes(ctx -> {
                                            Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
                                            String category = StringArgumentType.getString(ctx, "category");
                                            int count = 0;
                                            for (ServerPlayer sp : targets) {
                                                if (ServerDialogueHandler.forceTriggerDialogue(sp, category, null)) count++;
                                            }
                                            final int spoken = count;
                                            ctx.getSource().sendSuccess(() -> Component.literal("[Dialogues!] Triggered '" + category + "' for " + spoken + " player(s)."), true);
                                            return spoken;
                                        }))))
                .then(Commands.literal("custom")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("text", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
                                            String rawText = StringArgumentType.getString(ctx, "text");
                                            int count = 0;
                                            for (ServerPlayer sp : targets) {
                                                if (ServerDialogueHandler.forceTriggerCustomText(sp, rawText)) count++;
                                            }
                                            final int spoken = count;
                                            ctx.getSource().sendSuccess(() -> Component.literal("[Dialogues!] Sent custom dialogue for " + spoken + " player(s)."), true);
                                            return spoken;
                                        })))));
    }
}