package com.example.tiktoklive;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.text.Text;

import java.io.*;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public class TikTokLiveMod implements ModInitializer {
    static final int PORT = 8765;
    static final Queue<JsonObject> QUEUE = new ConcurrentLinkedQueue<>();
    static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("tiktoklive");
    static volatile MinecraftServer SERVER;
    static Process bridge;
    static volatile int received = 0;   // chat messages received from the bridge
    static volatile int links = 0;      // open bridge->mod connections

    @Override
    public void onInitialize() {
        Config.load();

        Thread t = new Thread(TikTokLiveMod::listen, "tiktok-listener");
        t.setDaemon(true);
        t.start();

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (int i = 0; i < 5; i++) {
                JsonObject e = QUEUE.poll();
                if (e == null) break;
                try { Handler.handle(server, e); } catch (Exception ex) { ex.printStackTrace(); }
            }
            Handler.tick(server);
        });

        CommandRegistrationCallback.EVENT.register((d, reg, env) -> Commands.register(d));

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            SERVER = server;
            Config.load();
            try {
                Path f = DIR.resolve("username.txt");
                if (Files.exists(f)) connect(Files.readString(f).trim());
            } catch (IOException ignored) {}
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> disconnect());
    }

    static void say(String msg) {
        MinecraftServer s = SERVER;
        if (s != null) s.execute(() -> s.getPlayerManager().broadcast(Text.literal(msg), false));
    }

    static synchronized boolean isConnected() { return bridge != null && bridge.isAlive(); }

    static synchronized void disconnect() {
        if (bridge != null) { Process p = bridge; bridge = null; p.destroy(); }
    }

    static void connect(String user) {
        disconnect();
        say("\u00a7e[TikTok] Connecting to @" + user + " ...");
        Thread t = new Thread(() -> {
            try {
                Files.createDirectories(DIR);
                copy("package.json");
                copy("bridge.js");
                Files.writeString(DIR.resolve("username.txt"), user);
                boolean win = System.getProperty("os.name").toLowerCase().contains("win");

                // Always run npm install: instant if up to date, and it upgrades an outdated library
                boolean first = !Files.exists(DIR.resolve("node_modules"));
                if (first) say("\u00a7e[TikTok] First-time setup (installing TikTok library, ~30s)...");
                Process npm = new ProcessBuilder(win ? "npm.cmd" : "npm", "install", "--no-audit", "--no-fund")
                    .directory(DIR.toFile()).redirectErrorStream(true).start();
                npm.getInputStream().transferTo(OutputStream.nullOutputStream());
                if (npm.waitFor() != 0) { say("\u00a7c[TikTok] npm install failed. Check your internet connection."); return; }

                ProcessBuilder pb = new ProcessBuilder("node", "bridge.js", user)
                    .directory(DIR.toFile()).redirectErrorStream(true);
                String key = Config.get().signApiKey;
                if (key != null && !key.isEmpty()) pb.environment().put("TIKTOK_SIGN_KEY", key);
                Process p = pb.start();
                synchronized (TikTokLiveMod.class) { bridge = p; }

                try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String l;
                    while ((l = br.readLine()) != null) {
                        System.out.println(l);
                        if (l.contains("connected to TikTok")) say("\u00a7a[TikTok] Connected! Chat now controls your world.");
                        else if (l.contains("failed")) say("\u00a7c[TikTok] " + l.replace("[bridge] ", ""));
                        else if (l.contains("[bridge] info") && Config.get().debug) say("\u00a77[TikTok] " + l.replace("[bridge] info: ", ""));
                    }
                }
                synchronized (TikTokLiveMod.class) {
                    if (bridge == p) { bridge = null; say("\u00a7c[TikTok] Connection stopped unexpectedly."); }
                }
            } catch (IOException e) {
                say("\u00a7c[TikTok] Couldn't start Node.js. Install it from https://nodejs.org then restart Minecraft.");
            } catch (InterruptedException ignored) {}
        }, "tiktok-launcher");
        t.setDaemon(true);
        t.start();
    }

    private static void copy(String name) throws IOException {
        try (InputStream in = TikTokLiveMod.class.getResourceAsStream("/bridge/" + name)) {
            Files.copy(in, DIR.resolve(name), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static String badgeInfo(JsonObject o) {
        StringBuilder sb = new StringBuilder();
        try {
            if (o.has("sub") && !o.get("sub").isJsonNull() && o.get("sub").getAsBoolean()) sb.append(" [subscriber]");
            if (o.has("gift") && !o.get("gift").isJsonNull()) sb.append(" [gift: ").append(o.get("gift").getAsString()).append("]");
            if (o.has("badges") && !o.get("badges").isJsonNull()) {
                String b = o.get("badges").getAsString();
                if (!b.isEmpty()) sb.append(" [badges: ").append(b.length() > 160 ? b.substring(0, 160) : b).append("]");
            }
        } catch (Exception ignored) {}
        return sb.toString();
    }

    private static void listen() {
        try (ServerSocket ss = new ServerSocket(PORT, 10, InetAddress.getByName("127.0.0.1"))) {
            while (true) {
                Socket s = ss.accept();
                Thread r = new Thread(() -> {
                    links++;
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            try {
                                JsonObject o = JsonParser.parseString(line).getAsJsonObject();
                                received++;
                                if (Config.get().debug) {
                                    String u = o.has("user") ? o.get("user").getAsString() : "?";
                                    String tx = o.has("text") ? o.get("text").getAsString() : "";
                                    say("\u00a77[TikTok chat] " + u + ": " + tx + badgeInfo(o));
                                }
                                if (QUEUE.size() < 200) QUEUE.add(o);
                            } catch (Exception ignored) {}
                        }
                    } catch (Exception ignored) {}
                    links--;
                }, "tiktok-reader");
                r.setDaemon(true);
                r.start();
            }
        } catch (Exception e) {
            e.printStackTrace();
            say("\u00a7c[TikTok] Couldn't open port " + PORT + " (is another Minecraft open?)");
        }
    }
}
