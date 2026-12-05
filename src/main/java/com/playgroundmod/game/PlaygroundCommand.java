package com.playgroundmod.game;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * /playground start | leave | reset | join <player> | where
 * /playground goto <step> | skip      (cheats: op level 2)
 */
public final class PlaygroundCommand {
    public static void init() {
        Smoke.init();
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(
                CommandManager.literal("playground")
                        .then(CommandManager.literal("start").executes(ctx -> {
                            Sessions.startOrResume(ctx.getSource().getPlayerOrThrow());
                            return 1;
                        }))
                        .then(CommandManager.literal("leave").executes(ctx -> {
                            Session s = Sessions.of(ctx.getSource().getPlayerOrThrow());
                            if (s != null) Sessions.end(s, false);
                            return 1;
                        }))
                        .then(CommandManager.literal("reset").executes(ctx -> {
                            Sessions.reset(ctx.getSource().getPlayerOrThrow());
                            ctx.getSource().sendFeedback(() -> Text.literal("Progress wiped. Use the card to start over."), false);
                            return 1;
                        }))
                        .then(CommandManager.literal("where").executes(ctx -> {
                            Session s = Sessions.of(ctx.getSource().getPlayerOrThrow());
                            ctx.getSource().sendFeedback(() -> Text.literal(s == null ? "Not playing." :
                                    "Step " + s.stepId() + " · season " + s.season + " · " + s.roster.size() + " contestants · pot " + s.pot), false);
                            return 1;
                        }))
                        .then(CommandManager.literal("join").then(CommandManager.argument("host", EntityArgumentType.player()).executes(ctx -> {
                            ServerPlayerEntity host = EntityArgumentType.getPlayer(ctx, "host");
                            boolean ok = Sessions.join(host, ctx.getSource().getPlayerOrThrow());
                            ctx.getSource().sendFeedback(() -> Text.literal(ok ? "Joined." : "Couldn't join.").formatted(ok ? Formatting.GREEN : Formatting.RED), false);
                            return ok ? 1 : 0;
                        })))
                        .then(CommandManager.literal("smoke").requires(src -> src.hasPermissionLevel(4)).executes(ctx -> {
                            Smoke.start(ctx.getSource().getServer());
                            return 1;
                        }))
                        .then(CommandManager.literal("skip").requires(src -> src.hasPermissionLevel(2)).executes(ctx -> {
                            Session s = Sessions.of(ctx.getSource().getPlayerOrThrow());
                            if (s != null) s.advance();
                            return 1;
                        }))
                        .then(CommandManager.literal("goto").requires(src -> src.hasPermissionLevel(2))
                                .then(CommandManager.argument("step", StringArgumentType.word())
                                        .suggests((ctx, b) -> {
                                            for (Flow.Entry e : Flow.ENTRIES) b.suggest(e.id());
                                            return b.buildFuture();
                                        })
                                        .executes(ctx -> {
                                            ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                                            Session s = Sessions.of(p);
                                            if (s == null) { Sessions.startOrResume(p); s = Sessions.of(p); }
                                            if (s == null) return 0;
                                            String id = StringArgumentType.getString(ctx, "step");
                                            Debug.prepareFor(s, id);
                                            s.jumpTo(id);
                                            return 1;
                                        })))
        ));
    }
}
