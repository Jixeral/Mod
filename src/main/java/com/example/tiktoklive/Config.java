package com.example.tiktoklive;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;

/** Saved to config/tiktoklive/config.json. Edit with commands or by hand (then /tiktok reload). */
public class Config {
    public boolean enabled = true;
    public boolean allowMobs = true;
    public boolean allowBlocks = true;
    public boolean debug = false;            // echo every incoming TikTok chat message in game chat
    public boolean allowHostile = true;      // false = chat can't spawn monsters
    public int cooldownSeconds = 3;          // per viewer
    public int maxPerMessage = 3;            // "zombie x3"
    public int maxChatMobsAlive = 40;        // total chat-spawned mobs allowed at once
    public int maxEventsPerMinute = 30;      // global spam limit
    public int chunkLayers = 3;              // how deep the block change goes
    public String signApiKey = "";
    public TreeSet<String> blockedMobs = new TreeSet<>(java.util.List.of("ender_dragon", "wither", "warden"));
    public TreeSet<String> blockedBlocks = new TreeSet<>();
    public TreeSet<String> bannedUsers = new TreeSet<>();

    private static Config INSTANCE = new Config();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    static Config get() { return INSTANCE; }
    private static Path file() { return TikTokLiveMod.DIR.resolve("config.json"); }

    static synchronized void load() {
        try {
            if (Files.exists(file())) {
                Config c = GSON.fromJson(Files.readString(file()), Config.class);
                if (c != null) {
                    if (c.blockedMobs == null) c.blockedMobs = new TreeSet<>();
                    if (c.blockedBlocks == null) c.blockedBlocks = new TreeSet<>();
                    if (c.bannedUsers == null) c.bannedUsers = new TreeSet<>();
                    if (c.signApiKey == null) c.signApiKey = "";
                    INSTANCE = c;
                }
            } else save();
        } catch (Exception e) { e.printStackTrace(); }
    }

    static synchronized void save() {
        try {
            Files.createDirectories(TikTokLiveMod.DIR);
            Files.writeString(file(), GSON.toJson(INSTANCE));
        } catch (IOException e) { e.printStackTrace(); }
    }
}
