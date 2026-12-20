package com.example.tiktoklive;

import com.google.gson.JsonObject;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.SpawnReason;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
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
    private static final Pattern COUNT_LEAD = Pattern.compile("^x?(\\d{1,2}) (.+)$");
    private static final Pattern COUNT_TRAIL = Pattern.compile("^(.+) x?(\\d{1,2})$");

    private record Change(RegistryKey<World> world, Map<BlockPos, BlockState> old) {}

    // Always blocked, can't be un-blacklisted (they break the game / world)
    private static final Set<String> HARD_BLOCKED = Set.of(
        "air", "cave_air", "void_air", "bedrock", "barrier", "command_block", "chain_command_block",
        "repeating_command_block", "structure_block", "structure_void", "jigsaw", "light",
        "end_portal", "end_portal_frame", "nether_portal", "end_gateway", "moving_piston", "piston_head");

    private static Map<String, Identifier> MOBS, BLOCKS;

    private static Map<String, Identifier> index(Set<Identifier> ids) {
        Map<String, Identifier> m = new HashMap<>();
        for (Identifier id : ids) {
            if (!m.containsKey(id.getPath()) || id.getNamespace().equals("minecraft")) m.put(id.getPath(), id);
        }
        return m;
    }

    private static Identifier find(Map<String, Identifier> map, String key) {
        Identifier id = map.get(key);
        if (id == null && key.length() > 3 && key.endsWith("s")) id = map.get(key.substring(0, key.length() - 1)); // zombies -> zombie
        return id;
    }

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

        String text = str(e, "text").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_ ]", " ").trim().replaceAll("\\s+", " ");
        if (text.isEmpty() || text.length() > 50) return;

        if (MOBS == null) { MOBS = index(Registries.ENTITY_TYPE.getIds()); BLOCKS = index(Registries.BLOCK.getIds()); }

        if (tryAction(server, p, id, nick, text.replace(' ', '_'), 1)) return;

        Matcher m = COUNT_LEAD.matcher(text);
        int n; String rest;
        if (m.matches()) { n = Integer.parseInt(m.group(1)); rest = m.group(2); }
        else {
            m = COUNT_TRAIL.matcher(text);
            if (!m.matches()) return;
            n = Integer.parseInt(m.group(2)); rest = m.group(1);
        }
        tryAction(server, p, id, nick, rest.replace(' ', '_'), Math.max(1, Math.min(n, c.maxPerMessage)));
    }

    /** Returns true if the text matched a mob/block name (even if it was refused), so we stop parsing. */
    private static boolean tryAction(MinecraftServer s, ServerPlayerEntity p, String id, String nick, String key, int count) {
        Config c = Config.get();
        Identifier mobId = find(MOBS, key);
        Identifier blockId = find(BLOCKS, key);

        if (mobId != null) {
            EntityType<?> type = Registries.ENTITY_TYPE.get(mobId);
            if (type.isSummonable() && !c.blockedMobs.contains(mobId.getPath())
                && (c.allowHostile || type.getSpawnGroup() != SpawnGroup.MONSTER)) {
                if (!c.allowMobs) return true;
                ServerWorld w = p.getServerWorld();
                int room = c.maxChatMobsAlive - aliveChatMobs(w);
                if (room <= 0 || !ready(c, id)) return true;
                int spawned = 0;
                for (int i = 0; i < Math.min(count, room); i++) if (spawn(p, type, nick)) spawned++;
                if (spawned > 0) announce(s, p, nick, "summoned " + (spawned > 1 ? spawned + "x " : "a ") + pretty(mobId));
                return true;
            }
        }

        if (blockId != null && !HARD_BLOCKED.contains(blockId.getPath()) && !c.blockedBlocks.contains(blockId.getPath())) {
            if (!c.allowBlocks || !ready(c, id)) return true;
            convertChunk(p, Registries.BLOCK.get(blockId));
            announce(s, p, nick, "turned the chunk into " + pretty(blockId));
            return true;
        }
        return mobId != null || blockId != null;
    }

    private static String pretty(Identifier id) { return id.getPath().replace('_', ' '); }

    /** Per-viewer cooldown + global spam limit. */
    private static boolean ready(Config c, String id) {
        long now = System.currentTimeMillis();
        Long last = LAST.get(id);
        if (last != null && now - last < c.cooldownSeconds * 1000L) return false;
        while (!RECENT.isEmpty() && now - RECENT.peekFirst() > 60_000) RECENT.pollFirst();
        if (RECENT.size() >= c.maxEventsPerMinute) return false;
        LAST.put(id, now);
        RECENT.addLast(now);
        return true;
    }

    private static void announce(MinecraftServer s, ServerPlayerEntity p, String nick, String what) {
        Text msg = Text.literal(nick).formatted(Formatting.YELLOW, Formatting.BOLD)
            .append(Text.literal(" " + what).formatted(Formatting.WHITE));
        s.getPlayerManager().broadcast(msg, false);
        p.sendMessage(msg, true);
    }

    private static int aliveChatMobs(ServerWorld w) {
        int n = 0;
        for (Entity en : w.iterateEntities()) if (en.getCommandTags().contains(TAG)) n++;
        return n;
    }

    /** Replaces the top N surface layers of the chunk the streamer stands in (undoable). */
    private static void convertChunk(ServerPlayerEntity p, Block block) {
        ServerWorld w = p.getServerWorld();
        ChunkPos cp = new ChunkPos(p.getBlockPos());
        int layers = Math.max(1, Math.min(10, Config.get().chunkLayers));
        Map<BlockPos, BlockState> old = new HashMap<>();
        BlockState state = block.getDefaultState();
        for (int x = cp.getStartX(); x <= cp.getEndX(); x++) {
            for (int z = cp.getStartZ(); z <= cp.getEndZ(); z++) {
                int top = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z);
                for (int d = 1; d <= layers; d++) {
                    if (top - d < w.getBottomY()) continue;
                    BlockPos bp = new BlockPos(x, top - d, z);
                    old.put(bp, w.getBlockState(bp));
                    w.setBlockState(bp, state);
                }
            }
        }
        UNDO.addFirst(new Change(w.getRegistryKey(), old));
        while (UNDO.size() > 5) UNDO.removeLast();
    }

    private static boolean spawn(ServerPlayerEntity p, EntityType<?> type, String name) {
        ServerWorld w = p.getServerWorld();
        double ang = RNG.nextDouble() * Math.PI * 2;
        double dist = 3 + RNG.nextDouble() * 4;
        int x = (int) (p.getX() + Math.cos(ang) * dist);
        int z = (int) (p.getZ() + Math.sin(ang) * dist);
        int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (Math.abs(y - p.getBlockY()) > 12) y = p.getBlockY();
        Entity en = type.spawn(w, new BlockPos(x, y, z), SpawnReason.COMMAND);
        if (en == null) return false;
        en.setCustomName(Text.literal(name));
        en.setCustomNameVisible(true);
        en.addCommandTag(TAG);
        return true;
    }

    // ---- used by commands ----
    static int undo(MinecraftServer s) {
        Change ch = UNDO.pollFirst();
        if (ch == null) return -1;
        ServerWorld w = s.getWorld(ch.world());
        if (w == null) return 0;
        ch.old().forEach(w::setBlockState);
        return ch.old().size();
    }

    static int clear(MinecraftServer s) {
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
