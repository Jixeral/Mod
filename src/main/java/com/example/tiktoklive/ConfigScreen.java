package com.example.tiktoklive;

import me.shedaniel.clothconfig2.api.AbstractConfigListEntry;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.function.Consumer;

/** Settings screen: press the menu key (default K), or Mods -> TikTok Live Chat Control. Needs Cloth Config installed. */
public final class ConfigScreen {
    private static TreeSet<String> clean(List<String> in) {
        TreeSet<String> out = new TreeSet<>();
        for (String s : in) {
            s = s.toLowerCase(Locale.ROOT).replace("!", "").trim();
            int i = s.indexOf(':');
            if (i >= 0) s = s.substring(i + 1);
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    public static Screen create(Screen parent) {
        Config c = Config.get();
        ConfigBuilder b = ConfigBuilder.create().setParentScreen(parent).setTitle(Text.literal("TikTok Live Chat Control"));
        b.setSavingRunnable(Config::save);
        ConfigEntryBuilder e = b.entryBuilder();

        // ---------------- General ----------------
        ConfigCategory g = b.getOrCreateCategory(Text.literal("General"));
        g.addEntry(bool(e, "Chat control ON", c.enabled, true, v -> c.enabled = v));
        g.addEntry(bool(e, "Chat can spawn mobs", c.allowMobs, true, v -> c.allowMobs = v));
        g.addEntry(bool(e, "Chat can change blocks", c.allowBlocks, true, v -> c.allowBlocks = v));
        g.addEntry(bool(e, "Allow hostile mobs", c.allowHostile, true, v -> c.allowHostile = v));
        g.addEntry(bool(e, "Allow !commands", c.allowCommands, true, v -> c.allowCommands = v));
        g.addEntry(bool(e, "Allow splash / linger potions", c.allowSplash, true, v -> c.allowSplash = v));
        g.addEntry(bool(e, "Allow give (\"give netherite chestplate\")", c.allowGive, true, v -> c.allowGive = v));
        g.addEntry(num(e, "Typo fixing: 0 off, 1 strict, 2 normal, 3 loose", c.typoTolerance, 2, 0, 3, v -> c.typoTolerance = v));
        g.addEntry(bool(e, "Fix typos inside /commands too", c.autoCorrectSlash, true, v -> c.autoCorrectSlash = v));
        g.addEntry(bool(e, "Show incoming chat + badges (debug)", c.debug, false, v -> c.debug = v));
        g.addEntry(e.startStrField(Text.literal("Euler Stream key"), c.signApiKey).setDefaultValue("")
            .setSaveConsumer(v -> c.signApiKey = v.trim()).build());

        // ---------------- Limits ----------------
        ConfigCategory l = b.getOrCreateCategory(Text.literal("Limits"));
        l.addEntry(num(e, "Cooldown per viewer (sec)", c.cooldownSeconds, 3, 0, 3600, v -> c.cooldownSeconds = v));
        l.addEntry(num(e, "!command cooldown per viewer (sec)", c.commandCooldownSeconds, 10, 0, 3600, v -> c.commandCooldownSeconds = v));
        l.addEntry(num(e, "Max mobs per message (\"zombie x10\")", c.maxMobsPerMessage, 10, 1, 100000, v -> c.maxMobsPerMessage = v));
        l.addEntry(num(e, "Max objects per message (\"400 tnt\")", c.maxObjectsPerMessage, 400, 1, 1000000, v -> c.maxObjectsPerMessage = v));
        l.addEntry(num(e, "Max chat-spawned mobs alive at once", c.maxChatMobsAlive, 60, 1, 100000, v -> c.maxChatMobsAlive = v));
        l.addEntry(num(e, "Max TNT alive at once", c.maxTntAlive, 500, 1, 1000000, v -> c.maxTntAlive = v));
        l.addEntry(num(e, "Spawn speed (spawns per tick - raise for huge counts)", c.spawnsPerTick, 30, 1, 1000, v -> c.spawnsPerTick = v));
        l.addEntry(num(e, "Max items per give", c.maxGiveCount, 64, 1, 3200, v -> c.maxGiveCount = v));
        l.addEntry(num(e, "Spam limit (events per minute, everyone)", c.maxEventsPerMinute, 30, 1, 100000, v -> c.maxEventsPerMinute = v));
        l.addEntry(num(e, "Potion effect length (sec)", c.effectSeconds, 20, 1, 3600, v -> c.effectSeconds = v));
        l.addEntry(num(e, "Max potion level", c.maxEffectLevel, 5, 1, 10, v -> c.maxEffectLevel = v));
        l.addEntry(e.startTextDescription(Text.literal("Per-mob limits below override the two 'per message' numbers. Format: name=number, e.g. creeper=5  or  tnt=2000")).build());
        l.addEntry(strList(e, "Per-mob limits (name=number)", c.mobLimits, v -> c.mobLimits = v));

        // ---------------- Mobs ----------------
        ConfigCategory m = b.getOrCreateCategory(Text.literal("Mobs"));
        m.addEntry(bool(e, "WHITELIST mode (only mobs in the allowed list work)", c.mobWhitelistMode, false, v -> c.mobWhitelistMode = v));
        m.addEntry(list(e, "Blocked mobs (blacklist)", c.blockedMobs, v -> c.blockedMobs = v));
        m.addEntry(list(e, "Allowed mobs (whitelist)", c.allowedMobs, v -> c.allowedMobs = v));

        // ---------------- Blocks & chunk ----------------
        ConfigCategory k = b.getOrCreateCategory(Text.literal("Blocks & Chunk"));
        k.addEntry(bool(e, "Change the WHOLE chunk (off = top layers only)", c.fullChunk, true, v -> c.fullChunk = v));
        k.addEntry(num(e, "Layers when not whole chunk", c.chunkLayers, 3, 1, 10, v -> c.chunkLayers = v));
        k.addEntry(num(e, "Safe bubble around you (blocks)", c.chunkProtectRadius, 3, 0, 10, v -> c.chunkProtectRadius = v));
        k.addEntry(bool(e, "Keep chests, furnaces, signs, beds, spawners...", c.protectBlockEntities, true, v -> c.protectBlockEntities = v));
        k.addEntry(bool(e, "WHITELIST mode (only blocks in the allowed list work)", c.blockWhitelistMode, false, v -> c.blockWhitelistMode = v));
        k.addEntry(list(e, "Protected blocks (never replaced)", c.protectedBlocks, v -> c.protectedBlocks = v));
        k.addEntry(list(e, "Blocked blocks (blacklist)", c.blockedBlocks, v -> c.blockedBlocks = v));
        k.addEntry(list(e, "Allowed blocks (whitelist)", c.allowedBlocks, v -> c.allowedBlocks = v));

        // ---------------- !commands & items ----------------
        ConfigCategory cm = b.getOrCreateCategory(Text.literal("!Commands & Items"));
        cm.addEntry(e.startTextDescription(Text.literal("Built-in !commands: " + String.join(", ", Fun.BUILTIN.keySet()))).build());
        cm.addEntry(e.startTextDescription(Text.literal("Fan club !commands: " + String.join(", ", Fun.FAN.keySet()))).build());
        cm.addEntry(list(e, "DISABLED !commands (type the name, e.g. kill, nuke)", c.disabledCommands, v -> c.disabledCommands = v));
        cm.addEntry(list(e, "Blocked give items", c.blockedItems, v -> c.blockedItems = v));
        cm.addEntry(list(e, "Blocked potion effects", c.blockedEffects, v -> c.blockedEffects = v));
        cm.addEntry(strList(e, "Custom !commands  (trigger=cmd1;cmd2)", c.customCommands, v -> {
            ArrayList<String> out = new ArrayList<>();
            for (String s : v) if (s.contains("=")) out.add(s.trim());
            c.customCommands = out;
        }));

        // ---------------- Slash commands ----------------
        ConfigCategory sl = b.getOrCreateCategory(Text.literal("/Commands"));
        sl.addEntry(bool(e, "Viewers can type /commands (e.g. /give @s diamond)", c.allowRawCommands, true, v -> c.allowRawCommands = v));
        sl.addEntry(num(e, "Permission level they run at (2 = normal, 4 = EVERYTHING)", c.rawCommandLevel, 2, 1, 4, v -> c.rawCommandLevel = v));
        sl.addEntry(num(e, "Cooldown per viewer (sec)", c.rawCommandCooldownSeconds, 5, 0, 3600, v -> c.rawCommandCooldownSeconds = v));
        sl.addEntry(list(e, "BLOCKED /commands (blacklist, e.g. gamemode, kill)", c.blockedCommands, v -> c.blockedCommands = v));
        sl.addEntry(bool(e, "WHITELIST mode (only commands in the allowed list work)", c.commandWhitelistMode, false, v -> c.commandWhitelistMode = v));
        sl.addEntry(list(e, "Allowed /commands (whitelist)", c.allowedCommands, v -> c.allowedCommands = v));

        // ---------------- Fan club ----------------
        ConfigCategory fc = b.getOrCreateCategory(Text.literal("Fan Club"));
        fc.addEntry(e.startTextDescription(Text.literal("Fans get \u2605 gold names, faster cooldowns, bigger limits and the fan-only !commands. "
            + "Turn on 'Show incoming chat' in General to see what a fan's badges look like, then add a matching word below.")).build());
        fc.addEntry(bool(e, "Fan club perks ON", c.fanClubEnabled, true, v -> c.fanClubEnabled = v));
        fc.addEntry(bool(e, "Auto-detect fans from TikTok badges", c.fanAutoDetect, true, v -> c.fanAutoDetect = v));
        fc.addEntry(strList(e, "Badge words that mean 'fan' (matched in badge info)", c.fanBadgeKeywords, v -> c.fanBadgeKeywords = v));
        fc.addEntry(list(e, "Fans added by hand (TikTok @handles, lowercase)", c.fans, v -> c.fans = v));
        fc.addEntry(num(e, "Fan cooldown (sec)", c.fanCooldownSeconds, 1, 0, 3600, v -> c.fanCooldownSeconds = v));
        fc.addEntry(num(e, "Fan !command cooldown (sec)", c.fanCommandCooldownSeconds, 3, 0, 3600, v -> c.fanCommandCooldownSeconds = v));
        fc.addEntry(num(e, "Fan limit multiplier (x mobs / items per message)", c.fanLimitMultiplier, 3, 1, 1000, v -> c.fanLimitMultiplier = v));
        fc.addEntry(list(e, "Mobs only fans can summon (e.g. wither, warden)", c.fanMobs, v -> c.fanMobs = v));
        fc.addEntry(list(e, "Extra !commands only fans can use", c.fanOnlyCommands, v -> c.fanOnlyCommands = v));

        // ---------------- Multiplayer ----------------
        ConfigCategory mp = b.getOrCreateCategory(Text.literal("Multiplayer"));
        mp.addEntry(e.startTextDescription(Text.literal("Friends who join (Essential / LAN) are hit too. 'all' = everyone, 'streamer' = only you, "
            + "'random' = one random player. Viewers can also aim it: '!abduct Steve'. Only you (the host) can use /tiktok commands.")).build());
        mp.addEntry(e.startStrField(Text.literal("Who do events hit? (streamer / all / random)"), c.targetMode).setDefaultValue("all")
            .setSaveConsumer(v -> { String mode = v.trim().toLowerCase(Locale.ROOT); if (mode.equals("streamer") || mode.equals("all") || mode.equals("random")) c.targetMode = mode; }).build());
        mp.addEntry(e.startStrField(Text.literal("Your Minecraft name (blank = the host)"), c.streamerName).setDefaultValue("")
            .setSaveConsumer(v -> c.streamerName = v.trim()).build());
        mp.addEntry(list(e, "Players chat can never affect (lowercase names)", c.excludedPlayers, v -> c.excludedPlayers = v));

        // ---------------- Heart Me ----------------
        ConfigCategory ht = b.getOrCreateCategory(Text.literal("Heart Me"));
        ht.addEntry(e.startTextDescription(Text.literal("Viewers who send the Heart Me gift unlock these !commands: " + String.join(", ", Heart.CMDS.keySet()))).build());
        ht.addEntry(e.startTextDescription(Text.literal("To switch one off, add its name to 'DISABLED !commands' in the !Commands & Items tab.")).build());
        ht.addEntry(bool(e, "Heart Me perks ON", c.heartEnabled, true, v -> c.heartEnabled = v));
        ht.addEntry(bool(e, "Require a Heart Me gift (off = everyone can use them)", c.heartRequireGift, true, v -> c.heartRequireGift = v));
        ht.addEntry(bool(e, "Fan club members can use them without gifts", c.fansUseHeartCommands, true, v -> c.fansUseHeartCommands = v));
        ht.addEntry(bool(e, "Safe mode (slow-falling / resistance on risky events)", c.heartSafeMode, true, v -> c.heartSafeMode = v));
        ht.addEntry(num(e, "Special uses per Heart Me gift", c.heartUsesPerGift, 5, 1, 10000, v -> c.heartUsesPerGift = v));
        ht.addEntry(num(e, "Special command cooldown per viewer (sec)", c.heartCooldownSeconds, 5, 0, 3600, v -> c.heartCooldownSeconds = v));
        ht.addEntry(strList(e, "Gift names that count as Heart Me", c.heartGiftNames, v -> c.heartGiftNames = v));

        // ---------------- Viewers ----------------
        ConfigCategory vw = b.getOrCreateCategory(Text.literal("Viewers"));
        vw.addEntry(list(e, "Banned viewers (TikTok @handles, lowercase)", c.bannedUsers, v -> c.bannedUsers = v));

        return b.build();
    }

    private static AbstractConfigListEntry<?> bool(ConfigEntryBuilder e, String name, boolean val, boolean def, Consumer<Boolean> save) {
        return e.startBooleanToggle(Text.literal(name), val).setDefaultValue(def).setSaveConsumer(save).build();
    }

    private static AbstractConfigListEntry<?> num(ConfigEntryBuilder e, String name, int val, int def, int min, int max, Consumer<Integer> save) {
        return e.startIntField(Text.literal(name), val).setDefaultValue(def).setMin(min).setMax(max).setSaveConsumer(save).build();
    }

    private static AbstractConfigListEntry<?> list(ConfigEntryBuilder e, String name, TreeSet<String> val, Consumer<TreeSet<String>> save) {
        return e.startStrList(Text.literal(name), new ArrayList<>(val)).setDefaultValue(new ArrayList<>())
            .setSaveConsumer(v -> save.accept(clean(v))).build();
    }

    private static AbstractConfigListEntry<?> strList(ConfigEntryBuilder e, String name, ArrayList<String> val, Consumer<ArrayList<String>> save) {
        return e.startStrList(Text.literal(name), new ArrayList<>(val)).setDefaultValue(new ArrayList<>())
            .setSaveConsumer(v -> {
                ArrayList<String> out = new ArrayList<>();
                for (String s : v) if (!s.isBlank()) out.add(s.trim());
                save.accept(out);
            }).build();
    }
}
