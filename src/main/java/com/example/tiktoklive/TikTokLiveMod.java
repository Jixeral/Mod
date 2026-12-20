package com.example.tiktoklive;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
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

    @Override
    public void onInitialize() {
        Thread t = new Thread(TikTokLiveMod::listen, "tiktok-listener");
        t.setDaemon(true);
        t.start();

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (int i = 0; i < 5; i++) {
                JsonObject e = QUEUE.poll();
                if (e == null) break;
                try { Handler.handle(server, e); } catch (Exception ex) { ex.printStackTrace(); }
            }
        });

        CommandRegistrationCallback.EVENT.register((d, reg, env) -> d.register(
            CommandManager.literal("tiktok")
                .requires(s -> s.hasPermissionLevel(2) || s.getServer().isSingleplayer())
                .then(CommandManager.literal("connect")
                    .then(CommandManager.argument("username", StringArgumentType.word()).executes(ctx -> {
                        connect(StringArgumentType.getString(ctx, "username").replace("@", ""));
                        return 1;
                    })))
                .then(CommandManager.literal("disconnect").executes(ctx -> {
                    disconnect();
                    say("\u00a7e[TikTok] Disconnected.");
                    return 1;
                }))));

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            SERVER = server;
            try { // reconnect automatically to the last used account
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

    static synchronized void disconnect() {
        if (bridge != null) { bridge.destroy(); bridge = null; }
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

                if (!Files.exists(DIR.resolve("node_modules"))) {
                    say("\u00a7e[TikTok] First-time setup (installing TikTok library, ~30s)...");
                    Process npm = new ProcessBuilder(win ? "npm.cmd" : "npm", "install", "--no-audit", "--no-fund")
                        .directory(DIR.toFile()).redirectErrorStream(true).start();
                    npm.getInputStream().transferTo(OutputStream.nullOutputStream());
                    if (npm.waitFor() != 0) { say("\u00a7c[TikTok] npm install failed. Check your internet connection."); return; }
                }

                Process p = new ProcessBuilder("node", "bridge.js", user)
                    .directory(DIR.toFile()).redirectErrorStream(true).start();
                synchronized (TikTokLiveMod.class) { bridge = p; }
                try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String l;
                    while ((l = br.readLine()) != null) {
                        System.out.println(l);
                        if (l.contains("connected to TikTok")) say("\u00a7a[TikTok] Connected! Chat now controls your world.");
                        else if (l.contains("failed")) say("\u00a7c[TikTok] " + l.replace("[bridge] ", ""));
                    }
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

    private static void listen() {
        try (ServerSocket ss = new ServerSocket(PORT, 10, InetAddress.getLoopbackAddress())) {
            while (true) {
                Socket s = ss.accept();
                Thread r = new Thread(() -> {
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            try { if (QUEUE.size() < 200) QUEUE.add(JsonParser.parseString(line).getAsJsonObject()); }
                            catch (Exception ignored) {}
                        }
                    } catch (Exception ignored) {}
                }, "tiktok-reader");
                r.setDaemon(true);
                r.start();
            }
        } catch (Exception e) { e.printStackTrace(); }
    }
}
