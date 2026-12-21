package com.example.tiktoklive;

import com.google.gson.JsonObject;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.TntEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Handler {
    static final String TAG = "tiktok_chat";
    private static final Random RNG = new Random();
    private static final Map<String, Long> LAST = new HashMap<>();
    private static final Deque<Long> RECENT = new ArrayDeque<>();
    private static final Deque<Change> UNDO = new ArrayDeque<>();
    private static final Deque<Job> JOBS = new ArrayDeque<>();
    private static final Deque<Runnable> TASKS = new ArrayDeque<>();
    private static int pendingMobs = 0, pendingTnt = 0;

    private static final Pattern COUNT_LEAD = Pattern.compile("^x?(\\d{1,4}) (.+)$");
    private static final Pattern COUNT_TRAIL = Pattern.compile("^(.+) x?(\\d{1,4})$");
    private static final Pattern POTION = Pattern.compile("^(splash|linger) ([a-z_ ]+?)(?: (\\d{1,2}))?$");
    private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    private record Change(RegistryKey<World> world, Map<BlockPos, BlockState> old) {}
    private interface Job { boolean step(MinecraftServer s); }

    // Never replaced / never allowed as the target (they break the game)
    private static final Set<String> HARD_BLOCKED = Set.of(
        "air", "cave_air", "void_air", "bedrock", "barrier", "command_block", "chain_command_block",
        "repeating_command_block", "structure_block", "structure_void", "jigsaw", "light",
        "end_portal", "end_portal_frame", "nether_portal", "end_gateway", "moving_piston", "piston_head");

    private static Map<String, Identifier> MOBS, BLOCKS, ITEMS, EFFECTS;

    private static Map<String, Identifier> index(Set<Identifier> ids) {
        Map<String, Identifier> m = new HashMap<>();
        for (Identifier id : ids) {
            if (!m.containsKey(id.getPath()) || id.getNamespace().equals("minecraft")) m.put(id.getPath(), id);
        }
        return m;
    }
    private static Identifier find(Map<String, Identifier> map, String key) {
        Identifier id = map.get(key);
        if (id == null && key.length() > 3 && key.endsWith("s")) id = map.get(key.substring(0, key.length() - 1));
        return id;
    }
    private static void init() {
        if (MOBS != null) return;
        MOBS = index(Registries.ENTITY_TYPE.getIds());
        BLOCKS = index(Registries.BLOCK.getIds());
        ITEMS = index(Registries.ITEM.getIds());
        EFFECTS = index(Registries.STATUS_EFFECT.getIds());
    }

    // ------------------------------------------------------------------ per tick
    static void tick(MinecraftServer s) {
        int budget = 30;
        Runnable r;
        while (budget-- > 0 && (r = TASKS.pollFirst()) != null) {
            try { r.run(); } catch (Exception ex) { ex.printStackTrace(); }
        }
        Job j = JOBS.peekFirst();
        if (j != null) {
            boolean done;
            try { done = j.step(s); } catch (Exception ex) { ex.printStackTrace(); done = true; }
            if (done) JOBS.pollFirst();
        }
    }

    // ------------------------------------------------------------------ chat entry
    static void handle(MinecraftServer server, JsonObject e) {
        if (!"chat".equals(str(e, "type"))) return;
        Config c = Config.get();
        if (!c.enabled) return;
        List<ServerPlayerEntity> players = server.getPlayerManager().getPlayerList();
        if (players.isEmpty()) return;
        ServerPlayerEntity p = players.get(0); // the streamer

        String id = str(e, "id").toLowerCase(Locale.ROOT).replace("@", "");
        String nick = str(e, "user");
        if (nick.isEmpty()) nick = id;
        if (id.isEmpty()) id = nick.toLowerCase(Locale.ROOT);
        if (id.isEmpty() || c.bannedUsers.contains(id)) return;

        String orig = str(e, "text").trim();
        String raw = orig.toLowerCase(Locale.ROOT);
        if (raw.isEmpty() || raw.length() > 200) return;
        init();

        if (raw.startsWith("/")) {
            if (c.allowRawCommands) rawCommand(server, p, id, nick, orig.substring(1).trim());
            return;
        }
        if (raw.startsWith("!")) {
            if (c.allowCommands) command(server, p, id, nick, raw.substring(1).trim());
            return;
        }

        String text = raw.replaceAll("[^a-z0-9_ ]", " ").trim().replaceAll("\\s+", " ");
        if (text.isEmpty() || text.length() > 50) return;

        Matcher pm = POTION.matcher(text);
        if (pm.matches()) { potion(server, p, id, nick, pm.group(1), pm.group(2), pm.group(3)); return; }

        if (tryAction(server, p, id, nick, text.replace(' ', '_'), 1)) return;

        Matcher m = COUNT_LEAD.matcher(text);
        int n; String rest;
        if (m.matches()) { n = Integer.parseInt(m.group(1)); rest = m.group(2); }
        else {
            m = COUNT_TRAIL.matcher(text);
            if (!m.matches()) return;
            n = Integer.parseInt(m.group(2)); rest = m.group(1);
        }
        tryAction(server, p, id, nick, rest.replace(' ', '_'), Math.max(1, n));
    }

    // ------------------------------------------------------------------ mobs & blocks
    /** True if the text matched a mob/block name (even if refused), so parsing stops. */
    private static boolean tryAction(MinecraftServer s, ServerPlayerEntity p, String id, String nick, String key, int count) {
        Config c = Config.get();
        Identifier mobId = find(MOBS, key);
        Identifier blockId = find(BLOCKS, key);

        if (mobId != null) {
            EntityType<?> type = Registries.ENTITY_TYPE.get(mobId);
            if (type.isSummonable() && c.mobAllowed(mobId.getPath())
                && (c.allowHostile || type.getSpawnGroup() != SpawnGroup.MONSTER)) {
                if (!c.allowMobs) return true;
                ServerWorld w = p.getServerWorld();
                boolean tnt = type == EntityType.TNT;
                boolean living = type.getSpawnGroup() != SpawnGroup.MISC;
                int limit = living ? c.maxMobsPerMessage : c.maxObjectsPerMessage;
                int cap = tnt ? c.maxTntAlive : c.maxChatMobsAlive;
                int room = cap - alive(w, tnt) - (tnt ? pendingTnt : pendingMobs);
                int n = Math.min(Math.min(count, limit), room);
                if (n <= 0 || TASKS.size() > 3000 || !ready(c, id, c.cooldownSeconds)) return true;
                if (tnt) {
                    pendingTnt += n;
                    for (int i = 0; i < n; i++) TASKS.addLast(() -> { pendingTnt--; spawnTnt(p); });
                } else {
                    pendingMobs += n;
                    for (int i = 0; i < n; i++) TASKS.addLast(() -> { pendingMobs--; spawnMob(p, type, nick); });
                }
                announce(s, p, nick, "summoned " + (n > 1 ? n + "x " : "a ") + pretty(mobId));
                return true;
            }
        }

        if (blockId != null && !HARD_BLOCKED.contains(blockId.getPath()) && c.blockAllowed(blockId.getPath())) {
            if (!c.allowBlocks || !ready(c, id, c.cooldownSeconds)) return true;
            if (startChunk(p, Registries.BLOCK.get(blockId))) {
                announce(s, p, nick, "turned the chunk into " + pretty(blockId));
            }
            return true;
        }
        return mobId != null || blockId != null;
    }

    private static int alive(ServerWorld w, boolean tnt) {
        int n = 0;
        for (Entity en : w.iterateEntities()) {
            if (en.getCommandTags().contains(TAG) && (en instanceof TntEntity) == tnt) n++;
        }
        return n;
    }

    private static void spawnMob(ServerPlayerEntity p, EntityType<?> type, String name) {
        ServerWorld w = p.getServerWorld();
        double ang = RNG.nextDouble() * Math.PI * 2;
        double dist = 3 + RNG.nextDouble() * 5;
        int x = (int) (p.getX() + Math.cos(ang) * dist);
        int z = (int) (p.getZ() + Math.sin(ang) * dist);
        int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (Math.abs(y - p.getBlockY()) > 12) y = p.getBlockY();
        Entity en = type.spawn(w, new BlockPos(x, y, z), SpawnReason.COMMAND);
        if (en == null) return;
        en.setCustomName(Text.literal(name));
        en.setCustomNameVisible(true);
        en.addCommandTag(TAG);
    }

    /** TNT rains from the sky around you. */
    private static void spawnTnt(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        double ang = RNG.nextDouble() * Math.PI * 2;
        double dist = RNG.nextDouble() * 12;
        TntEntity t = new TntEntity(w, p.getX() + Math.cos(ang) * dist, p.getY() + 10 + RNG.nextInt(15),
            p.getZ() + Math.sin(ang) * dist, null);
        t.setFuse(50 + RNG.nextInt(60));
        t.addCommandTag(TAG);
        w.spawnEntity(t);
    }

    // ------------------------------------------------------------------ potions
    private static void potion(MinecraftServer s, ServerPlayerEntity p, String id, String nick, String kind, String effKey, String lvl) {
        Config c = Config.get();
        if (!c.allowSplash) return;
        Identifier eid = find(EFFECTS, effKey.trim().replace(' ', '_'));
        if (eid == null || c.blockedEffects.contains(eid.getPath())) return;
        if (!ready(c, id, c.cooldownSeconds)) return;
        int level = lvl == null ? 2 : Math.max(1, Math.min(Math.min(10, c.maxEffectLevel), Integer.parseInt(lvl)));
        boolean instant = eid.getPath().startsWith("instant_");
        int ticks = instant ? 1 : Math.max(1, c.effectSeconds) * 20;
        String item = kind.equals("linger") ? "lingering_potion" : "splash_potion";
        run(s, p, "summon minecraft:potion ~ ~2.5 ~ {Item:{id:\"minecraft:" + item + "\",count:1,components:{\"minecraft:potion_contents\":"
            + "{custom_effects:[{id:\"" + eid + "\",amplifier:" + (level - 1) + ",duration:" + ticks + "}]}}}}");
        announce(s, p, nick, "threw a " + (kind.equals("linger") ? "lingering" : "splash") + " potion of " + pretty(eid) + " " + ROMAN[level]);
    }

    // ------------------------------------------------------------------ !commands
    private static void command(MinecraftServer s, ServerPlayerEntity p, String id, String nick, String body) {
        Config c = Config.get();
        String[] parts = body.split("\\s+");
        String name = parts[0].replaceAll("[^a-z0-9_]", "");
        if (name.isEmpty() || c.disabledCommands.contains(name)) return;

        if (name.equals("help")) {
            if (!ready(c, "help", 15)) return;
            List<String> names = new ArrayList<>(Fun.BUILTIN.keySet());
            names.removeAll(c.disabledCommands);
            s.getPlayerManager().broadcast(Text.literal("Commands: !" + String.join(" !", names)
                + " !give <item> | splash <effect> | <mob> | <block> | 400 tnt").formatted(Formatting.GRAY), false);
            return;
        }
        if (name.equals("give")) { give(s, p, id, nick, parts); return; }

        String[] cmds = custom(c, name);
        if (cmds == null) cmds = Fun.BUILTIN.get(name);
        if (cmds == null) return;
        if (!ready(c, "cmd:" + id, c.commandCooldownSeconds)) return;
        for (String cmd : cmds) run(s, p, cmd);
        announce(s, p, nick, "used !" + name);
    }

    private static String[] custom(Config c, String name) {
        for (String line : c.customCommands) {
            int i = line.indexOf('=');
            if (i <= 0) continue;
            if (!line.substring(0, i).trim().toLowerCase(Locale.ROOT).replace("!", "").equals(name)) continue;
            String[] raw = line.substring(i + 1).split(";");
            List<String> out = new ArrayList<>();
            for (String r : raw) {
                r = r.trim();
                if (r.startsWith("/")) r = r.substring(1);
                if (!r.isEmpty()) out.add(r);
            }
            return out.toArray(new String[0]);
        }
        return null;
    }

    private static void give(MinecraftServer s, ServerPlayerEntity p, String id, String nick, String[] parts) {
        Config c = Config.get();
        if (!c.allowGive || parts.length < 2) return;
        Identifier iid = find(ITEMS, parts[1].replaceAll("[^a-z0-9_]", ""));
        if (iid == null || c.blockedItems.contains(iid.getPath())) return;
        int n = 1;
        if (parts.length > 2) { try { n = Math.max(1, Math.min(64, Integer.parseInt(parts[2]))); } catch (NumberFormatException ignored) {} }
        if (!ready(c, "cmd:" + id, c.commandCooldownSeconds)) return;
        run(s, p, "give @s " + iid + " " + n);
        announce(s, p, nick, "gave you " + n + "x " + pretty(iid));
    }

    /** Runs a vanilla command as the streamer at their position. Only streamer-defined or built-in text ever reaches here. */
    private static void run(MinecraftServer s, ServerPlayerEntity p, String cmd) {
        ServerCommandSource src = p.getCommandSource().withLevel(4).withSilent();
        s.getCommandManager().executeWithPrefix(src, cmd);
    }

    // ------------------------------------------------------------------ viewer slash commands
    /** lowercase, drop leading "/", drop "minecraft:" prefix and anything after { or [ */
    private static String clean(String t) {
        t = t.toLowerCase(Locale.ROOT);
        if (t.startsWith("/")) t = t.substring(1);
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            if (ch == '{' || ch == '[') { t = t.substring(0, i); break; }
        }
        int colon = t.indexOf(':');
        if (colon >= 0) t = t.substring(colon + 1);
        return t;
    }

    /** Returns null if the command is allowed, otherwise the reason it was refused. */
    private static String checkRaw(Config c, String cmd) {
        String[] tokens = cmd.split("\\s+");
        String first = clean(tokens[0]);
        if (first.isEmpty()) return "empty";
        if (c.commandWhitelistMode && !c.allowedCommands.contains(first)) return "not in the command whitelist";
        for (String t : tokens) {            // every word is checked, so "execute ... run stop" is caught too
            String n = clean(t);
            if (n.isEmpty()) continue;
            if (n.equals("tiktok")) return "protected";
            if (c.blockedCommands.contains(n)) return "blocked command '" + n + "'";
            if (c.blockedMobs.contains(n) || c.blockedBlocks.contains(n) || c.blockedItems.contains(n)
                || c.blockedEffects.contains(n)) return "blocked name '" + n + "'";
        }
        return null;
    }

    /** A viewer typed /something. Runs as the streamer (at the configured permission level). */
    private static void rawCommand(MinecraftServer s, ServerPlayerEntity p, String id, String nick, String cmd) {
        Config c = Config.get();
        if (cmd.isEmpty()) return;
        // phone keyboards capitalise things: lowercase it all unless the command carries quoted text
        int sp = cmd.indexOf(' ');
        String head = (sp < 0 ? cmd : cmd.substring(0, sp)).toLowerCase(Locale.ROOT);
        String tail = sp < 0 ? "" : cmd.substring(sp);
        if (!(tail.contains("\"") || tail.contains("'"))) tail = tail.toLowerCase(Locale.ROOT);
        cmd = head + tail;

        String why = checkRaw(c, cmd);
        if (why != null) {
            if (c.debug) p.sendMessage(Text.literal("[TikTok] refused /" + cmd + " (" + why + ")").formatted(Formatting.GRAY), false);
            return;
        }
        if (!ready(c, "raw:" + id, c.rawCommandCooldownSeconds)) return;
        ServerCommandSource src = p.getCommandSource().withLevel(Math.max(1, Math.min(4, c.rawCommandLevel))).withSilent();
        s.getCommandManager().executeWithPrefix(src, cmd);
        announce(s, p, nick, "ran /" + (cmd.length() > 60 ? cmd.substring(0, 60) + "..." : cmd));
    }

    // ------------------------------------------------------------------ chunk changes
    private static boolean startChunk(ServerPlayerEntity p, Block block) {
        if (JOBS.size() >= 3) return false;
        ChunkJob job = new ChunkJob(p, block, Config.get());
        UNDO.addFirst(new Change(job.w.getRegistryKey(), job.old));
        while (UNDO.size() > 3) UNDO.removeLast();
        JOBS.addLast(job);
        return true;
    }

    /** Spreads the block change over several ticks so the game doesn't freeze. */
    private static final class ChunkJob implements Job {
        final ServerWorld w;
        final BlockState target;
        final Map<BlockPos, BlockState> old = new HashMap<>();
        final Set<Block> protect = new HashSet<>();
        final boolean full, protectBE;
        final int layers, r2, startX, endX, startZ, endZ, minY, maxY;
        final BlockPos center;
        int x, y, z, changed;

        ChunkJob(ServerPlayerEntity p, Block block, Config c) {
            w = p.getServerWorld();
            target = block.getDefaultState();
            full = c.fullChunk;
            layers = Math.max(1, Math.min(10, c.chunkLayers));
            protectBE = c.protectBlockEntities;
            center = p.getBlockPos();
            r2 = c.chunkProtectRadius * c.chunkProtectRadius;
            ChunkPos cp = new ChunkPos(p.getBlockPos());
            startX = cp.getStartX(); endX = cp.getEndX(); startZ = cp.getStartZ(); endZ = cp.getEndZ();
            minY = w.getBottomY(); maxY = w.getTopY();
            x = startX; z = startZ; y = minY;
            Set<String> names = new HashSet<>(HARD_BLOCKED);
            names.addAll(c.protectedBlocks);
            for (String n : names) {
                Identifier bid = BLOCKS.get(n);
                if (bid != null) protect.add(Registries.BLOCK.get(bid));
            }
        }

        public boolean step(MinecraftServer s) {
            changed = 0;
            BlockPos.Mutable pos = new BlockPos.Mutable();
            if (!full) {
                for (int xx = startX; xx <= endX; xx++) for (int zz = startZ; zz <= endZ; zz++) {
                    int top = w.getTopY(Heightmap.Type.WORLD_SURFACE, xx, zz);
                    for (int d = 1; d <= layers; d++) {
                        if (top - d < minY) continue;
                        pos.set(xx, top - d, zz);
                        apply(pos);
                    }
                }
                return true;
            }
            int examined = 0;
            while (y < maxY) {
                pos.set(x, y, z);
                apply(pos);
                examined++;
                if (++z > endZ) { z = startZ; if (++x > endX) { x = startX; y++; } }
                if (examined >= 20000 || changed >= 2500) break;
            }
            return y >= maxY;
        }

        void apply(BlockPos pos) {
            BlockState st = w.getBlockState(pos);
            if (st.isAir()) return;
            Block b = st.getBlock();
            if (b == target.getBlock() || protect.contains(b)) return;
            if (protectBE && st.hasBlockEntity()) return;
            if (r2 > 0) {
                int dx = pos.getX() - center.getX(), dy = pos.getY() - center.getY(), dz = pos.getZ() - center.getZ();
                if (dx * dx + dy * dy + dz * dz <= r2) return;
            }
            old.put(pos.toImmutable(), st);
            w.setBlockState(pos, target, Block.NOTIFY_LISTENERS | Block.SKIP_DROPS);
            changed++;
        }
    }

    private static final class RestoreJob implements Job {
        final ServerWorld w;
        final Iterator<Map.Entry<BlockPos, BlockState>> it;
        RestoreJob(ServerWorld w, Map<BlockPos, BlockState> old) { this.w = w; this.it = old.entrySet().iterator(); }
        public boolean step(MinecraftServer s) {
            int n = 0;
            while (it.hasNext() && n++ < 3000) {
                Map.Entry<BlockPos, BlockState> en = it.next();
                w.setBlockState(en.getKey(), en.getValue(), Block.NOTIFY_LISTENERS | Block.SKIP_DROPS);
            }
            return !it.hasNext();
        }
    }

    // ------------------------------------------------------------------ helpers
    private static boolean ready(Config c, String key, int cooldownSeconds) {
        long now = System.currentTimeMillis();
        Long last = LAST.get(key);
        if (last != null && now - last < cooldownSeconds * 1000L) return false;
        while (!RECENT.isEmpty() && now - RECENT.peekFirst() > 60_000) RECENT.pollFirst();
        if (RECENT.size() >= c.maxEventsPerMinute) return false;
        LAST.put(key, now);
        RECENT.addLast(now);
        return true;
    }

    private static String pretty(Identifier id) { return id.getPath().replace('_', ' '); }

    private static void announce(MinecraftServer s, ServerPlayerEntity p, String nick, String what) {
        Text msg = Text.literal(nick).formatted(Formatting.YELLOW, Formatting.BOLD)
            .append(Text.literal(" " + what).formatted(Formatting.WHITE));
        s.getPlayerManager().broadcast(msg, false);
        p.sendMessage(msg, true);
    }

    // ---- used by commands ----
    static int undo(MinecraftServer s) {
        Change ch = UNDO.pollFirst();
        if (ch == null) return -1;
        ServerWorld w = s.getWorld(ch.world());
        if (w == null) return 0;
        JOBS.addLast(new RestoreJob(w, ch.old()));
        return ch.old().size();
    }

    static int clear(MinecraftServer s) {
        TASKS.clear(); pendingMobs = 0; pendingTnt = 0;
        int n = 0;
        for (ServerWorld w : s.getWorlds()) {
            List<Entity> list = new ArrayList<>();
            for (Entity en : w.iterateEntities()) if (en.getCommandTags().contains(TAG)) list.add(en);
            for (Entity en : list) { en.discard(); n++; }
        }
        return n;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
}
