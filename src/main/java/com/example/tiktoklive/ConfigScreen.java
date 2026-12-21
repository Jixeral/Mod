package com.example.tiktoklive;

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

/** Settings screen (Mod Menu -> TikTok Live Chat Control -> config button). Needs Cloth Config installed. */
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
        g.addEntry(bool(e, "Allow !give", c.allowGive, true, v -> c.allowGive = v));
        g.addEntry(bool(e, "Show incoming chat (debug)", c.debug, false, v -> c.debug = v));
        g.addEntry(e.startStrField(Text.literal("Euler Stream key"), c.signApiKey).setDefaultValue("")
            .setSaveConsumer(v -> c.signApiKey = v.trim()).build());

        // ---------------- Limits ----------------
        ConfigCategory l = b.getOrCreateCategory(Text.literal("Limits"));
        l.addEntry(num(e, "Cooldown per viewer (sec)", c.cooldownSeconds, 3, 0, 300, v -> c.cooldownSeconds = v));
        l.addEntry(num(e, "!command cooldown per viewer (sec)", c.commandCooldownSeconds, 10, 0, 600, v -> c.commandCooldownSeconds = v));
        l.addEntry(num(e, "Max mobs per message (\"zombie x10\")", c.maxMobsPerMessage, 10, 1, 100, v -> c.maxMobsPerMessage = v));
        l.addEntry(num(e, "Max objects per message (\"400 tnt\")", c.maxObjectsPerMessage, 400, 1, 2000, v -> c.maxObjectsPerMessage = v));
        l.addEntry(num(e, "Max chat-spawned mobs alive", c.maxChatMobsAlive, 60, 1, 500, v -> c.maxChatMobsAlive = v));
        l.addEntry(num(e, "Max TNT alive", c.maxTntAlive, 500, 1, 2000, v -> c.maxTntAlive = v));
        l.addEntry(num(e, "Spam limit (events per minute)", c.maxEventsPerMinute, 30, 1, 600, v -> c.maxEventsPerMinute = v));
        l.addEntry(num(e, "Potion effect length (sec)", c.effectSeconds, 20, 1, 300, v -> c.effectSeconds = v));
        l.addEntry(num(e, "Max potion level", c.maxEffectLevel, 5, 1, 10, v -> c.maxEffectLevel = v));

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

        // ---------------- Commands & items ----------------
        ConfigCategory cm = b.getOrCreateCategory(Text.literal("Commands & Items"));
        cm.addEntry(list(e, "Disabled !commands (names only, e.g. kill)", c.disabledCommands, v -> c.disabledCommands = v));
        cm.addEntry(list(e, "Blocked !give items", c.blockedItems, v -> c.blockedItems = v));
        cm.addEntry(list(e, "Blocked potion effects", c.blockedEffects, v -> c.blockedEffects = v));
        cm.addEntry(e.startStrList(Text.literal("Custom !commands  (trigger=cmd1;cmd2)"), new ArrayList<>(c.customCommands))
            .setDefaultValue(new ArrayList<>()).setSaveConsumer(v -> {
                ArrayList<String> out = new ArrayList<>();
                for (String s : v) if (s.contains("=")) out.add(s.trim());
                c.customCommands = out;
            }).build());

        // ---------------- Slash commands ----------------
        ConfigCategory sl = b.getOrCreateCategory(Text.literal("Slash Commands"));
        sl.addEntry(bool(e, "Viewers can type /commands (e.g. /give @s diamond)", c.allowRawCommands, true, v -> c.allowRawCommands = v));
        sl.addEntry(num(e, "Permission level they run at (2 = normal, 4 = EVERYTHING)", c.rawCommandLevel, 2, 1, 4, v -> c.rawCommandLevel = v));
        sl.addEntry(num(e, "Cooldown per viewer (sec)", c.rawCommandCooldownSeconds, 5, 0, 600, v -> c.rawCommandCooldownSeconds = v));
        sl.addEntry(list(e, "Blocked /commands (blacklist)", c.blockedCommands, v -> c.blockedCommands = v));
        sl.addEntry(bool(e, "WHITELIST mode (only commands in the allowed list work)", c.commandWhitelistMode, false, v -> c.commandWhitelistMode = v));
        sl.addEntry(list(e, "Allowed /commands (whitelist)", c.allowedCommands, v -> c.allowedCommands = v));

        // ---------------- Viewers ----------------
        ConfigCategory vw = b.getOrCreateCategory(Text.literal("Viewers"));
        vw.addEntry(list(e, "Banned viewers (TikTok @handles, lowercase)", c.bannedUsers, v -> c.bannedUsers = v));

        return b.build();
    }

    private static me.shedaniel.clothconfig2.api.AbstractConfigListEntry<?> bool(ConfigEntryBuilder e, String name, boolean val, boolean def, Consumer<Boolean> save) {
        return e.startBooleanToggle(Text.literal(name), val).setDefaultValue(def).setSaveConsumer(save).build();
    }

    private static me.shedaniel.clothconfig2.api.AbstractConfigListEntry<?> num(ConfigEntryBuilder e, String name, int val, int def, int min, int max, Consumer<Integer> save) {
        return e.startIntField(Text.literal(name), val).setDefaultValue(def).setMin(min).setMax(max).setSaveConsumer(save).build();
    }

    private static me.shedaniel.clothconfig2.api.AbstractConfigListEntry<?> list(ConfigEntryBuilder e, String name, TreeSet<String> val, Consumer<TreeSet<String>> save) {
        return e.startStrList(Text.literal(name), new ArrayList<>(val)).setDefaultValue(new ArrayList<>())
            .setSaveConsumer(v -> save.accept(clean(v))).build();
    }
}
