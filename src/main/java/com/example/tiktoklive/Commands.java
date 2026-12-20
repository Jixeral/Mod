package com.example.tiktoklive;

import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

public final class Commands {
    private static void reply(CommandContext<ServerCommandSource> c, String msg) {
        c.getSource().sendFeedback(() -> Text.literal(msg), false);
    }

    private static String norm(String s) {
        s = s.toLowerCase(Locale.ROOT).replace("@", "").trim();
        int i = s.indexOf(':');
        return i >= 0 ? s.substring(i + 1) : s;
    }

    static void register(CommandDispatcher<ServerCommandSource> d) {
        LiteralArgumentBuilder<ServerCommandSource> root = literal("tiktok")
            .requires(s -> s.hasPermissionLevel(2) || s.getServer().isSingleplayer());

        root.then(literal("connect").then(argument("username", StringArgumentType.word()).executes(c -> {
            TikTokLiveMod.connect(StringArgumentType.getString(c, "username").replace("@", "").toLowerCase(Locale.ROOT));
            return 1;
        })));
        root.then(literal("disconnect").executes(c -> { TikTokLiveMod.disconnect(); reply(c, "[TikTok] Disconnected."); return 1; }));
        root.then(literal("key").then(argument("apikey", StringArgumentType.greedyString()).executes(c -> {
            Config.get().signApiKey = StringArgumentType.getString(c, "apikey").trim();
            Config.save();
            reply(c, "[TikTok] Key saved. Run /tiktok connect <name> again.");
            return 1;
        })));

        root.then(literal("pause").executes(c -> { Config.get().enabled = false; Config.save(); reply(c, "[TikTok] Chat control PAUSED."); return 1; }));
        root.then(literal("resume").executes(c -> { Config.get().enabled = true; Config.save(); reply(c, "[TikTok] Chat control RESUMED."); return 1; }));
        root.then(literal("reload").executes(c -> { Config.load(); reply(c, "[TikTok] Config reloaded."); return 1; }));

        root.then(toggle("mobs", (cfg, v) -> cfg.allowMobs = v));
        root.then(toggle("blocks", (cfg, v) -> cfg.allowBlocks = v));
        root.then(toggle("debug", (cfg, v) -> cfg.debug = v));
        root.then(literal("test").then(argument("text", StringArgumentType.greedyString()).executes(c -> {
            JsonObject o = new JsonObject();
            o.addProperty("type", "chat");
            o.addProperty("id", "testviewer");
            o.addProperty("user", "TestViewer");
            o.addProperty("text", StringArgumentType.getString(c, "text"));
            TikTokLiveMod.QUEUE.add(o);
            reply(c, "[TikTok] Sent fake chat message: " + StringArgumentType.getString(c, "text"));
            return 1;
        })));
        root.then(toggle("hostile", (cfg, v) -> cfg.allowHostile = v));

        root.then(literal("set")
            .then(setInt("cooldown", 0, 300, (cfg, v) -> cfg.cooldownSeconds = v))
            .then(setInt("permessage", 1, 10, (cfg, v) -> cfg.maxPerMessage = v))
            .then(setInt("maxalive", 1, 500, (cfg, v) -> cfg.maxChatMobsAlive = v))
            .then(setInt("ratelimit", 1, 600, (cfg, v) -> cfg.maxEventsPerMinute = v))
            .then(setInt("layers", 1, 10, (cfg, v) -> cfg.chunkLayers = v)));

        root.then(literal("blacklist")
            .then(literal("mob")
                .then(listEdit(() -> Config.get().blockedMobs, true))
                .then(listEdit(() -> Config.get().blockedMobs, false)))
            .then(literal("block")
                .then(listEdit(() -> Config.get().blockedBlocks, true))
                .then(listEdit(() -> Config.get().blockedBlocks, false)))
            .then(literal("list").executes(c -> {
                Config cfg = Config.get();
                reply(c, "Blocked mobs: " + cfg.blockedMobs);
                reply(c, "Blocked blocks: " + cfg.blockedBlocks);
                reply(c, "Banned viewers: " + cfg.bannedUsers);
                return 1;
            })));

        root.then(literal("ban").then(argument("user", StringArgumentType.word()).executes(c -> {
            Config.get().bannedUsers.add(norm(StringArgumentType.getString(c, "user")));
            Config.save();
            reply(c, "[TikTok] Banned " + StringArgumentType.getString(c, "user") + " (use their TikTok @handle).");
            return 1;
        })));
        root.then(literal("unban").then(argument("user", StringArgumentType.word()).executes(c -> {
            Config.get().bannedUsers.remove(norm(StringArgumentType.getString(c, "user")));
            Config.save();
            reply(c, "[TikTok] Unbanned " + StringArgumentType.getString(c, "user"));
            return 1;
        })));

        root.then(literal("undo").executes(c -> {
            int n = Handler.undo(c.getSource().getServer());
            reply(c, n < 0 ? "[TikTok] Nothing to undo." : "[TikTok] Restored " + n + " blocks.");
            return 1;
        }));
        root.then(literal("clear").executes(c -> {
            reply(c, "[TikTok] Removed " + Handler.clear(c.getSource().getServer()) + " chat-spawned mobs.");
            return 1;
        }));

        root.then(literal("status").executes(c -> {
            Config cfg = Config.get();
            reply(c, "Connected: " + TikTokLiveMod.isConnected() + " | Active: " + cfg.enabled
                + " | Mobs: " + cfg.allowMobs + " | Blocks: " + cfg.allowBlocks + " | Hostile: " + cfg.allowHostile);
            reply(c, "Cooldown: " + cfg.cooldownSeconds + "s | Per message: " + cfg.maxPerMessage
                + " | Max alive: " + cfg.maxChatMobsAlive + " | Rate limit: " + cfg.maxEventsPerMinute + "/min | Layers: " + cfg.chunkLayers);
            reply(c, "Sign key set: " + !cfg.signApiKey.isEmpty());
            reply(c, "Bridge linked to mod: " + (TikTokLiveMod.links > 0) + " | Real chat messages received: " + TikTokLiveMod.received);
            return 1;
        }));

        d.register(root);
    }

    private static LiteralArgumentBuilder<ServerCommandSource> toggle(String name, BiConsumer<Config, Boolean> setter) {
        return literal(name).then(argument("value", BoolArgumentType.bool()).executes(c -> {
            boolean v = BoolArgumentType.getBool(c, "value");
            setter.accept(Config.get(), v);
            Config.save();
            reply(c, "[TikTok] " + name + " = " + v);
            return 1;
        }));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> setInt(String name, int min, int max, BiConsumer<Config, Integer> setter) {
        return literal(name).then(argument("value", IntegerArgumentType.integer(min, max)).executes(c -> {
            int v = IntegerArgumentType.getInteger(c, "value");
            setter.accept(Config.get(), v);
            Config.save();
            reply(c, "[TikTok] " + name + " = " + v);
            return 1;
        }));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> listEdit(Supplier<Set<String>> set, boolean add) {
        return literal(add ? "add" : "remove").then(argument("name", StringArgumentType.word()).executes(c -> {
            String n = norm(StringArgumentType.getString(c, "name"));
            boolean changed = add ? set.get().add(n) : set.get().remove(n);
            Config.save();
            reply(c, "[TikTok] " + (add ? "Blacklisted " : "Un-blacklisted ") + n + (changed ? "" : " (no change)"));
            return 1;
        }));
    }
}
