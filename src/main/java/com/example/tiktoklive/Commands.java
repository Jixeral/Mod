package com.example.tiktoklive;

import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.entity.Entity;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.List;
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

    /** Only the host (first player) or a level-4 admin can use /tiktok. A friend who joins can't. */
    static boolean allowed(ServerCommandSource s) {
        if (s.hasPermissionLevel(4)) return true;
        Entity en = s.getEntity();
        if (!(en instanceof ServerPlayerEntity pl)) return en == null;      // console
        List<ServerPlayerEntity> all = s.getServer().getPlayerManager().getPlayerList();
        return !all.isEmpty() && all.get(0) == pl;
    }

    static void register(CommandDispatcher<ServerCommandSource> d) {
        LiteralArgumentBuilder<ServerCommandSource> root = literal("tiktok")
            .requires(Commands::allowed);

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

        // ---- switches ----
        root.then(toggle("mobs", (cfg, v) -> cfg.allowMobs = v));
        root.then(toggle("blocks", (cfg, v) -> cfg.allowBlocks = v));
        root.then(toggle("hostile", (cfg, v) -> cfg.allowHostile = v));
        root.then(toggle("commands", (cfg, v) -> cfg.allowCommands = v));
        root.then(toggle("splash", (cfg, v) -> cfg.allowSplash = v));
        root.then(toggle("give", (cfg, v) -> cfg.allowGive = v));
        root.then(toggle("slash", (cfg, v) -> cfg.allowRawCommands = v));
        root.then(toggle("slashwhitelist", (cfg, v) -> cfg.commandWhitelistMode = v));
        root.then(toggle("autocorrectslash", (cfg, v) -> cfg.autoCorrectSlash = v));
        root.then(toggle("fullchunk", (cfg, v) -> cfg.fullChunk = v));
        root.then(toggle("protectcontainers", (cfg, v) -> cfg.protectBlockEntities = v));
        root.then(toggle("mobwhitelist", (cfg, v) -> cfg.mobWhitelistMode = v));
        root.then(toggle("blockwhitelist", (cfg, v) -> cfg.blockWhitelistMode = v));
        root.then(toggle("fanclub", (cfg, v) -> cfg.fanClubEnabled = v));
        root.then(toggle("fanauto", (cfg, v) -> cfg.fanAutoDetect = v));
        root.then(toggle("debug", (cfg, v) -> cfg.debug = v));

        // ---- numbers (set them as high as you like) ----
        root.then(literal("set")
            .then(setInt("typo", 0, 3, (cfg, v) -> cfg.typoTolerance = v))               // 0 off, 1 strict, 2 normal, 3 loose
            .then(setInt("cooldown", 0, 3600, (cfg, v) -> cfg.cooldownSeconds = v))
            .then(setInt("cmdcooldown", 0, 3600, (cfg, v) -> cfg.commandCooldownSeconds = v))
            .then(setInt("maxmobs", 1, 100000, (cfg, v) -> cfg.maxMobsPerMessage = v))
            .then(setInt("maxobjects", 1, 1000000, (cfg, v) -> cfg.maxObjectsPerMessage = v))
            .then(setInt("maxalive", 1, 100000, (cfg, v) -> cfg.maxChatMobsAlive = v))
            .then(setInt("maxtnt", 1, 1000000, (cfg, v) -> cfg.maxTntAlive = v))
            .then(setInt("spawnrate", 1, 1000, (cfg, v) -> cfg.spawnsPerTick = v))      // spawns per tick
            .then(setInt("maxgive", 1, 3200, (cfg, v) -> cfg.maxGiveCount = v))
            .then(setInt("ratelimit", 1, 100000, (cfg, v) -> cfg.maxEventsPerMinute = v))
            .then(setInt("layers", 1, 10, (cfg, v) -> cfg.chunkLayers = v))
            .then(setInt("protectradius", 0, 10, (cfg, v) -> cfg.chunkProtectRadius = v))
            .then(setInt("effectseconds", 1, 3600, (cfg, v) -> cfg.effectSeconds = v))
            .then(setInt("effectlevel", 1, 10, (cfg, v) -> cfg.maxEffectLevel = v))
            .then(setInt("slashlevel", 1, 4, (cfg, v) -> cfg.rawCommandLevel = v))
            .then(setInt("slashcooldown", 0, 3600, (cfg, v) -> cfg.rawCommandCooldownSeconds = v))
            .then(setInt("fancooldown", 0, 3600, (cfg, v) -> cfg.fanCooldownSeconds = v))
            .then(setInt("fancmdcooldown", 0, 3600, (cfg, v) -> cfg.fanCommandCooldownSeconds = v))
            .then(setInt("fanmultiplier", 1, 1000, (cfg, v) -> cfg.fanLimitMultiplier = v)));

        // per-mob spawn limits:  /tiktok limit set zombie 50   |  /tiktok limit remove zombie
        root.then(literal("limit")
            .then(literal("set").then(argument("name", StringArgumentType.word())
                .then(argument("max", IntegerArgumentType.integer(1, 1000000)).executes(c -> {
                    String n = norm(StringArgumentType.getString(c, "name"));
                    Config.get().mobLimits.removeIf(l -> l.toLowerCase(Locale.ROOT).startsWith(n + "="));
                    Config.get().mobLimits.add(n + "=" + IntegerArgumentType.getInteger(c, "max"));
                    Config.save();
                    reply(c, "[TikTok] Limit for " + n + " = " + IntegerArgumentType.getInteger(c, "max") + " per message");
                    return 1;
                }))))
            .then(literal("remove").then(argument("name", StringArgumentType.word()).executes(c -> {
                String n = norm(StringArgumentType.getString(c, "name"));
                Config.get().mobLimits.removeIf(l -> l.toLowerCase(Locale.ROOT).startsWith(n + "="));
                Config.save();
                reply(c, "[TikTok] Removed limit for " + n);
                return 1;
            })))
            .then(literal("list").executes(c -> { reply(c, "Per-mob limits: " + Config.get().mobLimits); return 1; })));

        // ---- blacklists / whitelists ----
        LiteralArgumentBuilder<ServerCommandSource> bl = literal("blacklist");
        addKind(bl, "mob", () -> Config.get().blockedMobs);
        addKind(bl, "block", () -> Config.get().blockedBlocks);
        addKind(bl, "item", () -> Config.get().blockedItems);
        addKind(bl, "effect", () -> Config.get().blockedEffects);
        addKind(bl, "command", () -> Config.get().disabledCommands);   // turns OFF a !command (also fan ones)
        addKind(bl, "slash", () -> Config.get().blockedCommands);      // blocks a /command viewers could type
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
            reply(c, "Allowed mobs (whitelist): " + cfg.allowedMobs + " | Allowed blocks: " + cfg.allowedBlocks
                + " | Allowed /commands: " + cfg.allowedCommands);
            reply(c, "Banned viewers: " + cfg.bannedUsers);
            return 1;
        }));
        root.then(bl);

        LiteralArgumentBuilder<ServerCommandSource> wl = literal("whitelist");
        addKind(wl, "mob", () -> Config.get().allowedMobs);
        addKind(wl, "block", () -> Config.get().allowedBlocks);
        addKind(wl, "slash", () -> Config.get().allowedCommands);
        root.then(wl);

        // ---- fan club ----
        LiteralArgumentBuilder<ServerCommandSource> fan = literal("fan");
        addKind(fan, "user", () -> Config.get().fans);                 // /tiktok fan user add <handle>
        addKind(fan, "mob", () -> Config.get().fanMobs);               // mobs only fans may summon
        addKind(fan, "command", () -> Config.get().fanOnlyCommands);   // extra !commands only fans may use
        fan.then(literal("list").executes(c -> {
            Config cfg = Config.get();
            reply(c, "Fan club enabled: " + cfg.fanClubEnabled + " | Auto-detect: " + cfg.fanAutoDetect + " | Keywords: " + cfg.fanBadgeKeywords);
            reply(c, "Fans (by hand): " + cfg.fans);
            reply(c, "Fan-only mobs: " + cfg.fanMobs + " | Extra fan-only !commands: " + cfg.fanOnlyCommands);
            reply(c, "Built-in fan commands: !" + String.join(" !", Fun.FAN.keySet()));
            return 1;
        }));
        root.then(fan);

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
            reply(c, "Fan club only: !" + String.join(" !", Fun.FAN.keySet()));
            reply(c, "Heart Me specials: !" + String.join(" !", Heart.CMDS.keySet()) + "  (!credits shows uses left)");
            reply(c, "Also: <mob>, <block>, 400 tnt, give <item>, splash <effect> [level], linger <effect>, /minecraft commands");
            return 1;
        }));

        root.then(literal("test").then(argument("text", StringArgumentType.greedyString()).executes(c -> {
            sendTest(StringArgumentType.getString(c, "text"), false);
            reply(c, "[TikTok] Sent fake chat message: " + StringArgumentType.getString(c, "text"));
            return 1;
        })));
        root.then(literal("testfan").then(argument("text", StringArgumentType.greedyString()).executes(c -> {
            sendTest(StringArgumentType.getString(c, "text"), true);
            reply(c, "[TikTok] Sent fake FAN chat message: " + StringArgumentType.getString(c, "text"));
            return 1;
        })));

        root.then(literal("status").executes(c -> {
            Config cfg = Config.get();
            reply(c, "Connected: " + TikTokLiveMod.isConnected() + " | Active: " + cfg.enabled + " | Mobs: " + cfg.allowMobs
                + " | Blocks: " + cfg.allowBlocks + " | Hostile: " + cfg.allowHostile + " | !commands: " + cfg.allowCommands
                + " | Splash: " + cfg.allowSplash + " | /commands: " + cfg.allowRawCommands + " (level " + cfg.rawCommandLevel + ")");
            reply(c, "Chunk: " + (cfg.fullChunk ? "WHOLE chunk" : cfg.chunkLayers + " layers") + " | Typo fixing: " + cfg.typoTolerance
                + "/3 | Cooldown: " + cfg.cooldownSeconds + "s / !cmd " + cfg.commandCooldownSeconds + "s");
            reply(c, "Max mobs/msg: " + cfg.maxMobsPerMessage + " | Max objects/msg: " + cfg.maxObjectsPerMessage + " | Alive cap: "
                + cfg.maxChatMobsAlive + " | TNT cap: " + cfg.maxTntAlive + " | Spawn rate: " + cfg.spawnsPerTick + "/tick | Rate limit: "
                + cfg.maxEventsPerMinute + "/min");
            reply(c, "Fan club: " + cfg.fanClubEnabled + " (auto " + cfg.fanAutoDetect + ", x" + cfg.fanLimitMultiplier + " limits, "
                + cfg.fans.size() + " added by hand) | Sign key set: " + !cfg.signApiKey.isEmpty());
            reply(c, "Events hit: " + cfg.targetMode + " (" + c.getSource().getServer().getPlayerManager().getPlayerList().size() + " online) | Heart Me: " + cfg.heartEnabled
                + " (needs gift: " + cfg.heartRequireGift + ", safe mode: " + cfg.heartSafeMode + ")");
            reply(c, "Bridge linked to mod: " + (TikTokLiveMod.links > 0) + " | Real chat messages received: " + TikTokLiveMod.received);
            return 1;
        }));

        // ---- multiplayer + Heart Me ----
        root.then(toggle("heartenabled", (cfg, v) -> cfg.heartEnabled = v));
        root.then(toggle("heartrequire", (cfg, v) -> cfg.heartRequireGift = v));
        root.then(toggle("fansheart", (cfg, v) -> cfg.fansUseHeartCommands = v));
        root.then(toggle("heartsafe", (cfg, v) -> cfg.heartSafeMode = v));
        root.then(literal("set")
            .then(setInt("heartuses", 1, 10000, (cfg, v) -> cfg.heartUsesPerGift = v))
            .then(setInt("heartcooldown", 0, 3600, (cfg, v) -> cfg.heartCooldownSeconds = v)));
        root.then(literal("target").then(argument("mode", StringArgumentType.word()).executes(c -> {
            String m = StringArgumentType.getString(c, "mode").toLowerCase(Locale.ROOT);
            if (!m.equals("streamer") && !m.equals("all") && !m.equals("random")) { reply(c, "Use: streamer, all or random"); return 0; }
            Config.get().targetMode = m;
            Config.save();
            reply(c, "[TikTok] Events now hit: " + m);
            return 1;
        })));
        root.then(literal("streamer").then(argument("name", StringArgumentType.word()).executes(c -> {
            Config.get().streamerName = StringArgumentType.getString(c, "name");
            Config.save();
            reply(c, "[TikTok] Streamer is now " + Config.get().streamerName);
            return 1;
        })));
        root.then(literal("exclude").then(listEdit(() -> Config.get().excludedPlayers, true)).then(listEdit(() -> Config.get().excludedPlayers, false)));
        root.then(literal("heart")
            .then(literal("add").then(argument("user", StringArgumentType.word()).then(argument("uses", IntegerArgumentType.integer(1, 100000)).executes(c -> {
                String u = norm(StringArgumentType.getString(c, "user"));
                Config.get().heartCredits.merge(u, IntegerArgumentType.getInteger(c, "uses"), Integer::sum);
                Config.save();
                reply(c, "[TikTok] " + u + " now has " + Config.get().heartCredits.get(u) + " special uses");
                return 1;
            }))))
            .then(literal("clear").then(argument("user", StringArgumentType.word()).executes(c -> {
                Config.get().heartCredits.remove(norm(StringArgumentType.getString(c, "user")));
                Config.save();
                reply(c, "[TikTok] Cleared.");
                return 1;
            })))
            .then(literal("list").executes(c -> { reply(c, "Special uses left: " + Config.get().heartCredits); return 1; })));
        root.then(literal("testgift").then(argument("gift", StringArgumentType.greedyString()).executes(c -> {
            JsonObject o = new JsonObject();
            o.addProperty("type", "gift");
            o.addProperty("id", "testgifter");
            o.addProperty("user", "TestGifter");
            o.addProperty("gift", StringArgumentType.getString(c, "gift"));
            o.addProperty("count", 1);
            TikTokLiveMod.QUEUE.add(o);
            reply(c, "[TikTok] Sent fake gift. Then try: /tiktok test !abduct   (as TestViewer) - or /tiktok testfan");
            return 1;
        })));
        root.then(literal("reset").executes(c -> {   // undo size / gravity / effects if something got stuck
            var server = c.getSource().getServer();
            for (ServerPlayerEntity pl : server.getPlayerManager().getPlayerList()) {
                ServerCommandSource src = pl.getCommandSource().withLevel(4).withSilent();
                for (String cmd : new String[]{"attribute @s minecraft:generic.scale base set 1", "attribute @s minecraft:generic.gravity base set 0.08",
                    "effect clear @s", "kill @e[type=minecraft:armor_stand,tag=tt_ufo]", "kill @e[type=minecraft:marker,tag=tt_room]"}) {
                    server.getCommandManager().executeWithPrefix(src, cmd);
                }
            }
            reply(c, "[TikTok] Reset everyone's size, gravity and effects.");
            return 1;
        }));

        d.register(root);
    }

    private static void sendTest(String text, boolean fan) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "chat");
        o.addProperty("id", fan ? "testfan" : "testviewer");
        o.addProperty("user", fan ? "TestFan" : "TestViewer");
        o.addProperty("text", text);
        o.addProperty("sub", fan);
        TikTokLiveMod.QUEUE.add(o);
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
