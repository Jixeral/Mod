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
        s = s.toLowerCase(Locale.ROOT).replace("@", "").replace("!", "").trim();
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

        // switches
        root.then(toggle("mobs", (cfg, v) -> cfg.allowMobs = v));
        root.then(toggle("blocks", (cfg, v) -> cfg.allowBlocks = v));
        root.then(toggle("hostile", (cfg, v) -> cfg.allowHostile = v));
        root.then(toggle("commands", (cfg, v) -> cfg.allowCommands = v));
        root.then(toggle("splash", (cfg, v) -> cfg.allowSplash = v));
        root.then(toggle("slash", (cfg, v) -> cfg.allowRawCommands = v));
        root.then(toggle("slashwhitelist", (cfg, v) -> cfg.commandWhitelistMode = v));
        root.then(toggle("give", (cfg, v) -> cfg.allowGive = v));
        root.then(toggle("fullchunk", (cfg, v) -> cfg.fullChunk = v));
        root.then(toggle("protectcontainers", (cfg, v) -> cfg.protectBlockEntities = v));
        root.then(toggle("mobwhitelist", (cfg, v) -> cfg.mobWhitelistMode = v));
        root.then(toggle("blockwhitelist", (cfg, v) -> cfg.blockWhitelistMode = v));
        root.then(toggle("debug", (cfg, v) -> cfg.debug = v));

        // numbers
        root.then(literal("set")
            .then(setInt("cooldown", 0, 300, (cfg, v) -> cfg.cooldownSeconds = v))
            .then(setInt("cmdcooldown", 0, 600, (cfg, v) -> cfg.commandCooldownSeconds = v))
            .then(setInt("maxmobs", 1, 100, (cfg, v) -> cfg.maxMobsPerMessage = v))
            .then(setInt("maxobjects", 1, 2000, (cfg, v) -> cfg.maxObjectsPerMessage = v))
            .then(setInt("maxalive", 1, 500, (cfg, v) -> cfg.maxChatMobsAlive = v))
            .then(setInt("maxtnt", 1, 2000, (cfg, v) -> cfg.maxTntAlive = v))
            .then(setInt("ratelimit", 1, 600, (cfg, v) -> cfg.maxEventsPerMinute = v))
            .then(setInt("layers", 1, 10, (cfg, v) -> cfg.chunkLayers = v))
            .then(setInt("protectradius", 0, 10, (cfg, v) -> cfg.chunkProtectRadius = v))
            .then(setInt("effectseconds", 1, 300, (cfg, v) -> cfg.effectSeconds = v))
            .then(setInt("effectlevel", 1, 10, (cfg, v) -> cfg.maxEffectLevel = v))
            .then(setInt("slashlevel", 1, 4, (cfg, v) -> cfg.rawCommandLevel = v))
            .then(setInt("slashcooldown", 0, 600, (cfg, v) -> cfg.rawCommandCooldownSeconds = v)));

        // blacklist / whitelist
        LiteralArgumentBuilder<ServerCommandSource> bl = literal("blacklist");
        addKind(bl, "mob", () -> Config.get().blockedMobs);
        addKind(bl, "block", () -> Config.get().blockedBlocks);
        addKind(bl, "item", () -> Config.get().blockedItems);
        addKind(bl, "effect", () -> Config.get().blockedEffects);
        addKind(bl, "command", () -> Config.get().disabledCommands);   // disables a !command
        addKind(bl, "slash", () -> Config.get().blockedCommands);       // blocks a /command viewers could type
        addKind(bl, "protected", () -> Config.get().protectedBlocks);  // blocks the chunk change never replaces
        bl.then(literal("list").executes(c -> {
            Config cfg = Config.get();
            reply(c, "Blocked mobs: " + cfg.blockedMobs);
            reply(c, "Blocked blocks: " + cfg.blockedBlocks);
            reply(c, "Blocked items: " + cfg.blockedItems);
            reply(c, "Blocked effects: " + cfg.blockedEffects);
            reply(c, "Disabled !commands: " + cfg.disabledCommands);
            reply(c, "Blocked /commands: " + cfg.blockedCommands);
            reply(c, "Protected from chunk change: " + cfg.protectedBlocks);
            reply(c, "Allowed mobs (whitelist): " + cfg.allowedMobs + " | Allowed blocks: " + cfg.allowedBlocks);
            reply(c, "Banned viewers: " + cfg.bannedUsers);
            return 1;
        }));
        root.then(bl);

        LiteralArgumentBuilder<ServerCommandSource> wl = literal("whitelist");
        addKind(wl, "mob", () -> Config.get().allowedMobs);
        addKind(wl, "block", () -> Config.get().allowedBlocks);
        addKind(wl, "slash", () -> Config.get().allowedCommands);
        root.then(wl);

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
            reply(c, n < 0 ? "[TikTok] Nothing to undo." : "[TikTok] Restoring " + n + " blocks...");
            return 1;
        }));
        root.then(literal("clear").executes(c -> {
            reply(c, "[TikTok] Removed " + Handler.clear(c.getSource().getServer()) + " chat-spawned entities.");
            return 1;
        }));
        root.then(literal("commands").executes(c -> {
            reply(c, "Viewer commands: !" + String.join(" !", Fun.BUILTIN.keySet()) + " !give <item> [n]");
            reply(c, "Also: <mob>, <block>, 400 tnt, splash <effect> [level], linger <effect>");
            return 1;
        }));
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
        root.then(literal("status").executes(c -> {
            Config cfg = Config.get();
            reply(c, "Connected: " + TikTokLiveMod.isConnected() + " | Active: " + cfg.enabled + " | Mobs: " + cfg.allowMobs
                + " | Blocks: " + cfg.allowBlocks + " | Hostile: " + cfg.allowHostile + " | !commands: " + cfg.allowCommands
                + " | Splash: " + cfg.allowSplash + " | /commands: " + cfg.allowRawCommands + " (level " + cfg.rawCommandLevel + ")");
            reply(c, "Chunk: " + (cfg.fullChunk ? "WHOLE chunk" : cfg.chunkLayers + " layers") + " | Cooldown: " + cfg.cooldownSeconds
                + "s / !cmd " + cfg.commandCooldownSeconds + "s | Max mobs/msg: " + cfg.maxMobsPerMessage
                + " | Max objects/msg: " + cfg.maxObjectsPerMessage + " | Rate limit: " + cfg.maxEventsPerMinute + "/min");
            reply(c, "Mob whitelist mode: " + cfg.mobWhitelistMode + " | Block whitelist mode: " + cfg.blockWhitelistMode
                + " | Sign key set: " + !cfg.signApiKey.isEmpty());
            reply(c, "Bridge linked to mod: " + (TikTokLiveMod.links > 0) + " | Real chat messages received: " + TikTokLiveMod.received);
            return 1;
        }));

        d.register(root);
    }

    private static void addKind(LiteralArgumentBuilder<ServerCommandSource> parent, String kind, Supplier<Set<String>> set) {
        parent.then(literal(kind).then(listEdit(set, true)).then(listEdit(set, false)));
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
            reply(c, "[TikTok] " + (add ? "Added " : "Removed ") + n + (changed ? "" : " (no change)"));
            return 1;
        }));
    }
}
