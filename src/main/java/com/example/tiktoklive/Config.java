package com.example.tiktoklive;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;

/** Saved to config/tiktoklive/config.json. Edit via Mod Menu, /tiktok commands, or by hand (then /tiktok reload). */
public class Config {
    // ---- switches ----
    public boolean enabled = true;
    public boolean allowMobs = true;
    public boolean allowBlocks = true;
    public boolean allowHostile = true;
    public boolean allowCommands = true;     // viewer !commands
    public boolean allowSplash = true;       // "splash poison"
    public boolean allowGive = true;         // "!give diamond"
    public boolean allowRawCommands = true;  // viewers can type /give, /summon, ... in chat
    public int rawCommandLevel = 2;          // permission level they run at (2 = normal cheats, 4 = everything)
    public int rawCommandCooldownSeconds = 5;
    public boolean commandWhitelistMode = false; // true = ONLY allowedCommands can be used
    public boolean debug = false;

    // ---- chunk changes ----
    public boolean fullChunk = true;          // true: whole chunk top to bottom, false: only top layers
    public int chunkLayers = 3;               // used when fullChunk = false
    public int chunkProtectRadius = 3;        // blocks around you that never change (so you don't get buried)
    public boolean protectBlockEntities = true; // keep chests, furnaces, spawners, signs, beds, etc.

    // ---- limits ----
    public int cooldownSeconds = 3;           // per viewer (mobs/blocks/potions)
    public int commandCooldownSeconds = 10;   // per viewer (!commands)
    public int maxMobsPerMessage = 10;        // "zombie x10"
    public int maxObjectsPerMessage = 400;    // "400 tnt"
    public int maxChatMobsAlive = 60;
    public int maxTntAlive = 500;
    public int maxEventsPerMinute = 30;       // spam limit for all of chat
    public int effectSeconds = 20;
    public int maxEffectLevel = 5;

    public String signApiKey = "";

    // ---- multiplayer (friend joins via Essential / LAN) ----
    public String targetMode = "all";           // "streamer" = only you, "all" = everyone in the world, "random" = one random player
    public String streamerName = "";            // your Minecraft name (blank = the first player, i.e. the host)
    public TreeSet<String> excludedPlayers = new TreeSet<>();   // lowercase names that chat never affects

    // ---- Heart Me gifts ----
    public boolean heartEnabled = true;
    public boolean heartRequireGift = true;     // false = everyone can use the special !commands
    public boolean fansUseHeartCommands = true; // fan club members don't need gifts
    public boolean heartSafeMode = true;        // adds slow-falling / resistance etc. to risky events
    public int heartUsesPerGift = 5;            // special commands unlocked per Heart Me
    public int heartCooldownSeconds = 5;
    public ArrayList<String> heartGiftNames = new ArrayList<>(List.of("heart me"));
    public TreeMap<String, Integer> heartCredits = new TreeMap<>();   // viewer handle -> uses left

    // ---- auto-correct ----
    public int typoTolerance = 2;               // 0 = off, 1 = strict, 2 = normal, 3 = loose
    public boolean autoCorrectSlash = true;     // fix typos inside /commands (uses Minecraft's own suggestions)

    // ---- more limits ----
    public int spawnsPerTick = 30;              // how fast queued spawns come out (raise for huge counts)
    public int maxGiveCount = 64;               // "give diamond 500"
    public ArrayList<String> mobLimits = new ArrayList<>();   // per-mob overrides, e.g. "creeper=5", "tnt=1000"

    // ---- fan club ----
    public boolean fanClubEnabled = true;
    public boolean fanAutoDetect = true;        // guess fan-club members from TikTok's badge info
    public ArrayList<String> fanBadgeKeywords = new ArrayList<>(List.of("fan", "subscri"));
    public TreeSet<String> fans = new TreeSet<>();   // handles you add by hand (always works)
    public int fanCooldownSeconds = 1;
    public int fanCommandCooldownSeconds = 3;
    public int fanLimitMultiplier = 3;          // fans get x this many spawns / items per message
    public TreeSet<String> fanMobs = new TreeSet<>(List.of("wither", "warden"));  // only fans may summon these
    public TreeSet<String> fanOnlyCommands = new TreeSet<>();  // extra !commands that only fans can use

    // ---- lists (names without "minecraft:") ----
    public boolean mobWhitelistMode = false;   // true = ONLY allowedMobs work
    public boolean blockWhitelistMode = false; // true = ONLY allowedBlocks work
    public TreeSet<String> blockedMobs = new TreeSet<>(List.of("ender_dragon", "wither", "warden"));
    public TreeSet<String> allowedMobs = new TreeSet<>();
    public TreeSet<String> blockedBlocks = new TreeSet<>();
    public TreeSet<String> allowedBlocks = new TreeSet<>();
    public TreeSet<String> protectedBlocks = new TreeSet<>(List.of(
        "end_portal_frame", "end_portal", "end_gateway", "nether_portal", "bedrock", "reinforced_deepslate",
        "spawner", "trial_spawner", "vault", "command_block", "chain_command_block", "repeating_command_block",
        "structure_block", "jigsaw", "barrier", "light"));
    public TreeSet<String> blockedItems = new TreeSet<>(List.of(
        "command_block", "chain_command_block", "repeating_command_block", "command_block_minecart",
        "structure_block", "structure_void", "jigsaw", "barrier", "light", "debug_stick", "bedrock",
        "spawner", "trial_spawner", "vault", "knowledge_book", "end_portal_frame", "reinforced_deepslate"));
    public TreeSet<String> blockedCommands = new TreeSet<>(List.of(
        "stop", "op", "deop", "ban", "ban-ip", "banlist", "pardon", "pardon-ip", "whitelist", "publish", "save-all",
        "save-off", "save-on", "setidletimeout", "kick", "transfer", "perf", "jfr", "debug", "reload", "datapack",
        "function", "say", "tellraw", "title", "msg", "tell", "w", "me", "teammsg", "tm"));
    public TreeSet<String> allowedCommands = new TreeSet<>(List.of(
        "give", "summon", "effect", "time", "weather", "tp", "teleport", "xp", "playsound", "particle", "setblock", "fill"));
    public TreeSet<String> blockedEffects = new TreeSet<>();
    public TreeSet<String> disabledCommands = new TreeSet<>(List.of("kill"));
    public TreeSet<String> bannedUsers = new TreeSet<>();
    // "trigger=command1;command2"  -> viewers type !trigger. Commands run at your position as you.
    public ArrayList<String> customCommands = new ArrayList<>(List.of(
        "pigrain=summon minecraft:pig ~ ~12 ~;summon minecraft:pig ~2 ~12 ~;summon minecraft:pig ~-2 ~12 ~"));

    // ---- helpers ----
    public boolean mobAllowed(String path) { return mobWhitelistMode ? allowedMobs.contains(path) : !blockedMobs.contains(path); }
    public boolean blockAllowed(String path) { return blockWhitelistMode ? allowedBlocks.contains(path) : !blockedBlocks.contains(path); }

    private void fix() {
        if (blockedMobs == null) blockedMobs = new TreeSet<>();
        if (allowedMobs == null) allowedMobs = new TreeSet<>();
        if (blockedBlocks == null) blockedBlocks = new TreeSet<>();
        if (allowedBlocks == null) allowedBlocks = new TreeSet<>();
        if (protectedBlocks == null) protectedBlocks = new TreeSet<>();
        if (blockedItems == null) blockedItems = new TreeSet<>();
        if (excludedPlayers == null) excludedPlayers = new TreeSet<>();
        if (heartCredits == null) heartCredits = new TreeMap<>();
        if (heartGiftNames == null) heartGiftNames = new ArrayList<>(List.of("heart me"));
        if (targetMode == null) targetMode = "all";
        if (streamerName == null) streamerName = "";
        if (mobLimits == null) mobLimits = new ArrayList<>();
        if (fanBadgeKeywords == null) fanBadgeKeywords = new ArrayList<>(List.of("fan", "subscri"));
        if (fans == null) fans = new TreeSet<>();
        if (fanMobs == null) fanMobs = new TreeSet<>();
        if (fanOnlyCommands == null) fanOnlyCommands = new TreeSet<>();
        if (blockedCommands == null) blockedCommands = new TreeSet<>();
        if (allowedCommands == null) allowedCommands = new TreeSet<>();
        if (blockedEffects == null) blockedEffects = new TreeSet<>();
        if (disabledCommands == null) disabledCommands = new TreeSet<>();
        if (bannedUsers == null) bannedUsers = new TreeSet<>();
        if (customCommands == null) customCommands = new ArrayList<>();
        if (signApiKey == null) signApiKey = "";
    }

    private static Config INSTANCE = new Config();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static Config get() { return INSTANCE; }
    private static Path file() { return TikTokLiveMod.DIR.resolve("config.json"); }

    public static synchronized void load() {
        try {
            if (Files.exists(file())) {
                Config c = GSON.fromJson(Files.readString(file()), Config.class);
                if (c != null) { c.fix(); INSTANCE = c; }
                save(); // rewrite so new options appear in the file
            } else save();
        } catch (Exception e) { e.printStackTrace(); }
    }

    public static synchronized void save() {
        try {
            Files.createDirectories(TikTokLiveMod.DIR);
            Files.writeString(file(), GSON.toJson(INSTANCE));
        } catch (IOException e) { e.printStackTrace(); }
    }
}
