package com.example.tiktoklive;

import com.google.gson.JsonObject;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.Heightmap;

import java.util.*;

public final class Handler {
    private static final Random RNG = new Random();
    private static final Map<String, Long> LAST = new HashMap<>();
    private static final long COOLDOWN_MS = 3000; // per viewer

    private static final Set<EntityType<?>> BLOCKED_MOBS = Set.of(EntityType.ENDER_DRAGON, EntityType.WITHER);
    private static final Set<String> BLOCKED_BLOCKS = Set.of(
        "air", "cave_air", "void_air", "bedrock", "barrier", "command_block", "chain_command_block",
        "repeating_command_block", "structure_block", "structure_void", "jigsaw", "light",
        "end_portal", "end_portal_frame", "nether_portal", "end_gateway", "moving_piston", "piston_head");

    // name -> id lookups, so other mods' mobs/blocks work too ("minecraft" wins on clashes)
    private static Map<String, Identifier> MOBS, BLOCKS;

    private static Map<String, Identifier> index(Set<Identifier> ids) {
        Map<String, Identifier> m = new HashMap<>();
        for (Identifier id : ids) {
            if (!m.containsKey(id.getPath()) || id.getNamespace().equals("minecraft")) m.put(id.getPath(), id);
        }
        return m;
    }

    static void handle(MinecraftServer server, JsonObject e) {
        if (!"chat".equals(str(e, "type"))) return;
        List<ServerPlayerEntity> players = server.getPlayerManager().getPlayerList();
        if (players.isEmpty()) return;
        ServerPlayerEntity p = players.get(0); // the streamer
        String user = str(e, "user");
        String key = str(e, "text").toLowerCase().replaceAll("[^a-z0-9_ ]", "").trim().replace(' ', '_');
        if (user.isEmpty() || key.isEmpty() || key.length() > 40) return;

        if (MOBS == null) { MOBS = index(Registries.ENTITY_TYPE.getIds()); BLOCKS = index(Registries.BLOCK.getIds()); }

        Identifier mobId = MOBS.get(key);
        if (mobId != null) {
            EntityType<?> type = Registries.ENTITY_TYPE.get(mobId);
            if (type.isSummonable() && !BLOCKED_MOBS.contains(type)) {
                if (cooling(user)) return;
                spawn(p, type, user);
                announce(server, p, user, "summoned a " + key.replace('_', ' '));
                return;
            }
        }

        Identifier blockId = BLOCKS.get(key);
        if (blockId != null && !BLOCKED_BLOCKS.contains(blockId.getPath())) {
            if (cooling(user)) return;
            convertChunk(p, Registries.BLOCK.get(blockId));
            announce(server, p, user, "turned the chunk into " + key.replace('_', ' '));
        }
    }

    private static void announce(MinecraftServer s, ServerPlayerEntity p, String user, String what) {
        Text msg = Text.literal(user).formatted(Formatting.YELLOW, Formatting.BOLD)
            .append(Text.literal(" " + what).formatted(Formatting.WHITE));
        s.getPlayerManager().broadcast(msg, false);
        p.sendMessage(msg, true); // also on the action bar so it's big on stream
    }

    private static boolean cooling(String user) {
        long now = System.currentTimeMillis();
        Long last = LAST.get(user);
        if (last != null && now - last < COOLDOWN_MS) return true;
        LAST.put(user, now);
        return false;
    }

    /** Replaces the top 3 surface layers of the chunk the streamer is standing in. */
    private static void convertChunk(ServerPlayerEntity p, Block block) {
        ServerWorld w = p.getServerWorld();
        ChunkPos cp = new ChunkPos(p.getBlockPos());
        for (int x = cp.getStartX(); x <= cp.getEndX(); x++) {
            for (int z = cp.getStartZ(); z <= cp.getEndZ(); z++) {
                int top = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z);
                for (int d = 1; d <= 3; d++) w.setBlockState(new BlockPos(x, top - d, z), block.getDefaultState());
            }
        }
    }

    private static void spawn(ServerPlayerEntity p, EntityType<?> type, String name) {
        ServerWorld w = p.getServerWorld();
        double ang = RNG.nextDouble() * Math.PI * 2;
        double dist = 3 + RNG.nextDouble() * 4;
        int x = (int) (p.getX() + Math.cos(ang) * dist);
        int z = (int) (p.getZ() + Math.sin(ang) * dist);
        int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (Math.abs(y - p.getBlockY()) > 12) y = p.getBlockY(); // nether roof / caves
        Entity en = type.spawn(w, new BlockPos(x, y, z), SpawnReason.COMMAND);
        if (en != null) { en.setCustomName(Text.literal(name)); en.setCustomNameVisible(true); }
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
}
