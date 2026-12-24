package com.example.tiktoklive;

import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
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
import net.minecraft.server.command.CommandOutput;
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
import java.util.concurrent.TimeUnit;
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
    private static boolean REPEAT = false, ACTED = false, PAID = false;     // multi-target bookkeeping
    private static final Set<String> RECENT_CHUNKS = new HashSet<>();
    private static final Set<String> NO_RANDOM = Set.of("ender_dragon", "wither", "giant");
    private record Timed(long due, long seq, Runnable r) {}
    private static final PriorityQueue<Timed> TIMED = new PriorityQueue<>(Comparator.comparingLong(Timed::due).thenComparingLong(Timed::seq));
    private static long tickNo = 0, seqNo = 0;
    private static void later(int ticks, Runnable r) { TIMED.add(new Timed(tickNo + ticks, seqNo++, r)); }

    private static final Pattern COUNT_LEAD = Pattern.compile("^x?(\\d{1,5}) (.+)$");
    private static final Pattern COUNT_TRAIL = Pattern.compile("^(.+) x?(\\d{1,5})$");
    private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
    private static final Set<String> FILLER = Set.of("me", "a", "an", "the", "some", "please", "pls", "my", "to");
    private static final Map<String, String> EFFECT_ALIAS = Map.ofEntries(
        Map.entry("jump", "jump_boost"), Map.entry("leaping", "jump_boost"), Map.entry("heal", "instant_health"),
        Map.entry("healing", "instant_health"), Map.entry("harming", "instant_damage"), Map.entry("damage", "instant_damage"),
        Map.entry("strong", "strength"), Map.entry("fire", "fire_resistance"), Map.entry("water", "water_breathing"),
        Map.entry("invisible", "invisibility"), Map.entry("slow", "slowness"), Map.entry("fast", "speed"),
        Map.entry("swiftness", "speed"), Map.entry("dolphin", "dolphins_grace"), Map.entry("fatigue", "mining_fatigue"),
        Map.entry("night", "night_vision"), Map.entry("vision", "night_vision"), Map.entry("fall", "slow_falling"),
        Map.entry("absorb", "absorption"), Map.entry("regen", "regeneration"), Map.entry("resist", "resistance"),
        Map.entry("glow", "glowing"));

    private record Viewer(String id, String nick, boolean fan) {}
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
    private static void init() {
        if (MOBS != null) return;
        MOBS = index(Registries.ENTITY_TYPE.getIds());
        BLOCKS = index(Registries.BLOCK.getIds());
        ITEMS = index(Registries.ITEM.getIds());
        EFFECTS = index(Registries.STATUS_EFFECT.getIds());
    }
    /** Exact name, also forgiving plurals ("zombies", "torches"). */
    private static Identifier exact(Map<String, Identifier> map, String key) {
        Identifier id = map.get(key);
        if (id == null && key.length() > 3 && key.endsWith("s")) id = map.get(key.substring(0, key.length() - 1));
        if (id == null && key.length() > 4 && key.endsWith("es")) id = map.get(key.substring(0, key.length() - 2));
        return id;
    }
    private static Identifier fuzzy(Map<String, Identifier> map, String key, Config c) {
        Fuzzy.Match m = Fuzzy.best(key, map.keySet(), c.typoTolerance);
        return m == null ? null : map.get(m.key());
    }

    // ------------------------------------------------------------------ per tick
    static void tick(MinecraftServer s) {
        tickNo++;
        while (!TIMED.isEmpty() && TIMED.peek().due() <= tickNo) {
            Timed t = TIMED.poll();
            try { t.r().run(); } catch (Exception ex) { ex.printStackTrace(); }
        }
        int budget = Math.max(1, Math.min(1000, Config.get().spawnsPerTick));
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
        String type = str(e, "type");
        if (!type.equals("chat") && !type.equals("gift")) return;
        Config c = Config.get();
        if (!c.enabled) return;
        if (server.getPlayerManager().getPlayerList().isEmpty()) return;

        String id = str(e, "id").toLowerCase(Locale.ROOT).replace("@", "");
        String nick = str(e, "user");
        if (nick.isEmpty()) nick = id;
        if (id.isEmpty()) id = nick.toLowerCase(Locale.ROOT);
        if (id.isEmpty() || c.bannedUsers.contains(id)) return;
        Viewer v = new Viewer(id, nick, isFan(c, id, e));
        init();

        if (type.equals("gift")) { gift(server, v, e); return; }

        String orig = str(e, "text").trim();
        String raw = orig.toLowerCase(Locale.ROOT);
        if (raw.isEmpty() || raw.length() > 200) return;

        // "!abduct Steve" aims it at one player
        String forced = null;
        if (raw.startsWith("!")) {
            String[] pp = raw.substring(1).trim().split("\\s+");
            if (pp.length > 1 && !pp[0].equals("give")) forced = pp[1];
        }
        List<ServerPlayerEntity> ps = targets(server, c, forced);
        if (ps.isEmpty()) return;
        try {
            ACTED = false; PAID = false;
            boolean first = true;
            for (ServerPlayerEntity p : ps) {
                REPEAT = !first;
                dispatch(server, p, v, orig, raw);
                if (first && !ACTED) break;     // nothing happened (cooldown, unknown word...) so don't repeat for the others
                first = false;
            }
        } finally { REPEAT = false; RECENT_CHUNKS.clear(); }
    }

    private static void dispatch(MinecraftServer server, ServerPlayerEntity p, Viewer v, String orig, String raw) {
        Config c = Config.get();
        if (raw.startsWith("/")) {
            if (c.allowRawCommands) rawCommand(server, p, v, orig.substring(1).trim());
            return;
        }
        if (raw.startsWith("!")) {
            if (c.allowCommands) command(server, p, v, raw.substring(1).trim());
            return;
        }

        String text = raw.replaceAll("[^a-z0-9_ ]", " ").trim().replaceAll("\\s+", " ");
        if (text.isEmpty() || text.length() > 60) return;

        if (friendlyGive(server, p, v, text)) return;
        if (friendlyPotion(server, p, v, text)) return;

        if (tryAction(server, p, v, text.replace(' ', '_'), 1, false)) return;   // exact names first

        Matcher m = COUNT_LEAD.matcher(text);
        int n = 0; String rest = null;
        if (m.matches()) { n = Integer.parseInt(m.group(1)); rest = m.group(2); }
        else {
            m = COUNT_TRAIL.matcher(text);
            if (m.matches()) { n = Integer.parseInt(m.group(2)); rest = m.group(1); }
        }
        if (rest != null && tryAction(server, p, v, rest.replace(' ', '_'), Math.max(1, n), true)) return;

        tryAction(server, p, v, text.replace(' ', '_'), 1, true);                // last: typo-tolerant
    }

    // ------------------------------------------------------------------ multiplayer targets
    private static ServerPlayerEntity streamerOf(MinecraftServer s, Config c) {
        List<ServerPlayerEntity> all = s.getPlayerManager().getPlayerList();
        if (!c.streamerName.isBlank()) {
            for (ServerPlayerEntity pl : all) if (pl.getGameProfile().getName().equalsIgnoreCase(c.streamerName.trim())) return pl;
        }
        return all.isEmpty() ? null : all.get(0);   // the host joins first
    }

    static List<ServerPlayerEntity> targets(MinecraftServer s, Config c, String forced) {
        List<ServerPlayerEntity> all = new ArrayList<>(s.getPlayerManager().getPlayerList());
        if (all.isEmpty()) return all;
        if (forced != null) {
            for (ServerPlayerEntity pl : all) if (pl.getGameProfile().getName().equalsIgnoreCase(forced)) return new ArrayList<>(List.of(pl));
        }
        ServerPlayerEntity st = streamerOf(s, c);
        all.removeIf(pl -> c.excludedPlayers.contains(pl.getGameProfile().getName().toLowerCase(Locale.ROOT)));
        String mode = c.targetMode.toLowerCase(Locale.ROOT);
        if (mode.equals("all")) return all;
        if (mode.equals("random")) return all.isEmpty() ? all : new ArrayList<>(List.of(all.get(RNG.nextInt(all.size()))));
        return st == null ? new ArrayList<>() : new ArrayList<>(List.of(st));
    }

    // ------------------------------------------------------------------ gifts (Heart Me)
    private static void gift(MinecraftServer s, Viewer v, JsonObject e) {
        Config c = Config.get();
        if (!c.heartEnabled) return;
        String g = str(e, "gift").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "").trim();
        boolean heart = false;
        for (String n : c.heartGiftNames) if (g.equals(n.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "").trim())) heart = true;
        if (!heart) return;
        int count = 1;
        try { count = Math.max(1, Math.min(1000, e.get("count").getAsInt())); } catch (Exception ignored) {}
        int add = count * Math.max(1, c.heartUsesPerGift);
        c.heartCredits.merge(v.id(), add, Integer::sum);
        Config.save();
        Text msg = Text.literal("\u2665 " + v.nick()).formatted(Formatting.LIGHT_PURPLE, Formatting.BOLD)
            .append(Text.literal(" sent Heart Me" + (count > 1 ? " x" + count : "") + "! +" + add
                + " special commands unlocked (try !abduct !kidnap !mini !yeet !web ... or !help)").formatted(Formatting.WHITE));
        s.getPlayerManager().broadcast(msg, false);
        for (ServerPlayerEntity p : targets(s, c, null)) {
            p.sendMessage(msg, true);
            if (Heart.CMDS.containsKey("love")) playHeart(s, p, "love");
        }
    }

    private static String randomMobId() {
        Config c = Config.get();
        List<String> ok = new ArrayList<>();
        for (Map.Entry<String, Identifier> en : MOBS.entrySet()) {
            EntityType<?> t = Registries.ENTITY_TYPE.get(en.getValue());
            if (t.isSummonable() && t.getSpawnGroup() != SpawnGroup.MISC && c.mobAllowed(en.getKey()) && !NO_RANDOM.contains(en.getKey())
                && (c.allowHostile || t.getSpawnGroup() != SpawnGroup.MONSTER)) ok.add(en.getValue().toString());
        }
        return ok.isEmpty() ? "minecraft:pig" : ok.get(RNG.nextInt(ok.size()));
    }

    /** Builds a Heart Me event for this player and schedules its timed steps. Steps re-find the player by UUID (survives death). */
    private static void playHeart(MinecraftServer s, ServerPlayerEntity p, String name) {
        UUID u = p.getUuid();
        long hi = u.getMostSignificantBits(), lo = u.getLeastSignificantBits();
        Heart.Ctx ctx = new Heart.Ctx(p.getGameProfile().getName(), new int[]{(int) (hi >> 32), (int) hi, (int) (lo >> 32), (int) lo},
            p.getX(), p.getY(), p.getZ(), p.getServerWorld().getRegistryKey().getValue().toString(), RNG, Handler::randomMobId);
        for (Heart.Step st : Heart.build(name, ctx, Config.get().heartSafeMode)) {
            if (st.delay() <= 0) run(s, p, st.cmd());
            else later(st.delay(), () -> {
                ServerPlayerEntity pp = s.getPlayerManager().getPlayer(u);
                if (pp != null) run(s, pp, st.cmd());
            });
        }
    }

    // ------------------------------------------------------------------ fan club
    private static boolean isFan(Config c, String id, JsonObject e) {
        if (!c.fanClubEnabled) return false;
        if (c.fans.contains(id)) return true;
        if (!c.fanAutoDetect) return false;
        try {
            if (e.has("sub") && !e.get("sub").isJsonNull() && e.get("sub").getAsBoolean()) return true;
        } catch (Exception ignored) {}
        String badges = str(e, "badges").toLowerCase(Locale.ROOT);
        if (badges.isEmpty()) return false;
        for (String k : c.fanBadgeKeywords) {
            if (!k.isBlank() && badges.contains(k.toLowerCase(Locale.ROOT).trim())) return true;
        }
        return false;
    }

    private static int limitFor(Config c, Viewer v, String path, int base) {
        int lim = base;
        for (String line : c.mobLimits) {
            int i = line.indexOf('=');
            if (i <= 0 || !line.substring(0, i).trim().toLowerCase(Locale.ROOT).equals(path)) continue;
            try { lim = Integer.parseInt(line.substring(i + 1).trim()); } catch (NumberFormatException ignored) {}
        }
        if (v.fan()) lim = (int) Math.min(1_000_000L, (long) lim * Math.max(1, c.fanLimitMultiplier));
        return Math.max(1, lim);
    }

    private static int cooldown(Config c, Viewer v) { return v.fan() ? c.fanCooldownSeconds : c.cooldownSeconds; }

    // ------------------------------------------------------------------ mobs & blocks
    /** True if the text matched a mob/block name (even if refused), so parsing stops. */
    private static boolean tryAction(MinecraftServer s, ServerPlayerEntity p, Viewer v, String key, int count, boolean typoOk) {
        Config c = Config.get();
        Identifier mobId = exact(MOBS, key), blockId = exact(BLOCKS, key);

        if (mobId == null && blockId == null && typoOk && c.typoTolerance > 0 && key.length() >= 4
            && key.chars().filter(ch -> ch == '_').count() <= 2) {
            Fuzzy.Match mm = Fuzzy.best(key, MOBS.keySet(), c.typoTolerance);
            Fuzzy.Match bm = Fuzzy.best(key, BLOCKS.keySet(), c.typoTolerance);
            if (mm != null && (bm == null || mm.score() <= bm.score())) mobId = MOBS.get(mm.key());
            else if (bm != null) blockId = BLOCKS.get(bm.key());
        }

        if (mobId != null) {
            EntityType<?> type = Registries.ENTITY_TYPE.get(mobId);
            String path = mobId.getPath();
            boolean allowedMob = c.mobAllowed(path) || (v.fan() && c.fanMobs.contains(path));
            if (type.isSummonable() && allowedMob && (c.allowHostile || type.getSpawnGroup() != SpawnGroup.MONSTER)) {
                if (!c.allowMobs) return true;
                ServerWorld w = p.getServerWorld();
                boolean tnt = type == EntityType.TNT;
                boolean living = type.getSpawnGroup() != SpawnGroup.MISC;
                int limit = limitFor(c, v, path, living ? c.maxMobsPerMessage : c.maxObjectsPerMessage);
                int cap = tnt ? c.maxTntAlive : c.maxChatMobsAlive;
                int room = cap - alive(w, tnt) - (tnt ? pendingTnt : pendingMobs);
                int n = Math.min(Math.min(count, limit), room);
                if (n <= 0 || TASKS.size() > 200_000 || !ready(c, v.id(), cooldown(c, v))) return true;
                if (tnt) {
                    pendingTnt += n;
                    for (int i = 0; i < n; i++) TASKS.addLast(() -> { pendingTnt--; spawnTnt(p); });
                } else {
                    pendingMobs += n;
                    for (int i = 0; i < n; i++) TASKS.addLast(() -> { pendingMobs--; spawnMob(p, type, v.nick()); });
                }
                announce(s, p, v, "summoned " + (n > 1 ? n + "x " : "a ") + pretty(mobId));
                return true;
            }
        }

        if (blockId != null && !HARD_BLOCKED.contains(blockId.getPath()) && c.blockAllowed(blockId.getPath())) {
            if (!c.allowBlocks || !ready(c, v.id(), cooldown(c, v))) return true;
            if (startChunk(p, Registries.BLOCK.get(blockId))) announce(s, p, v, "turned the chunk into " + pretty(blockId));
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

    // ------------------------------------------------------------------ "give netheire chestplat"
    private static boolean friendlyGive(MinecraftServer s, ServerPlayerEntity p, Viewer v, String text) {
        Config c = Config.get();
        String[] w = text.split(" ");
        if (w.length < 2) return false;
        boolean isGive = w[0].equals("give") || (c.typoTolerance > 0 && w[0].length() >= 4 && Fuzzy.dist(w[0], "give") <= 1);
        if (!isGive) return false;
        return giveFromWords(s, p, v, Arrays.asList(w).subList(1, w.length));
    }

    private static boolean giveFromWords(MinecraftServer s, ServerPlayerEntity p, Viewer v, List<String> words) {
        Config c = Config.get();
        if (!c.allowGive || c.disabledCommands.contains("give")) return false;
        List<String> w = new ArrayList<>();
        for (String x : words) {
            x = x.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
            if (!x.isEmpty() && !FILLER.contains(x)) w.add(x);
        }
        int n = 1;
        if (!w.isEmpty() && w.get(w.size() - 1).matches("\\d{1,4}")) n = Integer.parseInt(w.remove(w.size() - 1));
        else if (!w.isEmpty() && w.get(0).matches("\\d{1,4}")) n = Integer.parseInt(w.remove(0));
        if (w.isEmpty() || w.size() > 4) return false;

        String key = String.join("_", w);
        Identifier iid = exact(ITEMS, key);
        if (iid == null && c.typoTolerance > 0) iid = fuzzy(ITEMS, key, c);
        if (iid == null) return false;
        if (c.blockedItems.contains(iid.getPath())) return true;   // matched, but you blacklisted it

        long max = (long) Math.max(1, c.maxGiveCount) * (v.fan() ? Math.max(1, c.fanLimitMultiplier) : 1);
        n = (int) Math.max(1, Math.min(Math.min(3200, max), n));
        if (!ready(c, "cmd:" + v.id(), v.fan() ? c.fanCommandCooldownSeconds : c.commandCooldownSeconds)) return true;
        run(s, p, "give @s " + iid + " " + n);
        announce(s, p, v, "gave you " + n + "x " + pretty(iid));
        return true;
    }

    // ------------------------------------------------------------------ potions
    private static boolean friendlyPotion(MinecraftServer s, ServerPlayerEntity p, Viewer v, String text) {
        Config c = Config.get();
        String[] w = text.split(" ");
        if (w.length < 2 || w.length > 4) return false;
        String k = w[0], kind = null;
        if (k.startsWith("splash")) kind = "splash";
        else if (k.startsWith("linger")) kind = "linger";
        else if (c.typoTolerance > 0 && k.length() >= 5) {
            if (Fuzzy.dist(k, "splash") <= 1) kind = "splash";
            else if (Fuzzy.dist(k, "linger") <= 1) kind = "linger";
        }
        if (kind == null) return false;

        List<String> rest = new ArrayList<>(Arrays.asList(w).subList(1, w.length));
        String lvl = null;
        if (rest.size() > 1 && rest.get(rest.size() - 1).matches("\\d{1,2}")) lvl = rest.remove(rest.size() - 1);
        String key = String.join("_", rest);
        key = EFFECT_ALIAS.getOrDefault(key, key);
        Identifier eid = exact(EFFECTS, key);
        if (eid == null && c.typoTolerance > 0) eid = fuzzy(EFFECTS, key, c);
        if (eid == null) return false;

        if (!c.allowSplash || c.blockedEffects.contains(eid.getPath())) return true;
        if (!ready(c, v.id(), cooldown(c, v))) return true;
        int level = lvl == null ? 2 : Math.max(1, Math.min(Math.min(10, c.maxEffectLevel), Integer.parseInt(lvl)));
        boolean instant = eid.getPath().startsWith("instant_");
        int ticks = instant ? 1 : Math.max(1, c.effectSeconds) * 20;
        String item = kind.equals("linger") ? "lingering_potion" : "splash_potion";
        run(s, p, "summon minecraft:potion ~ ~2.5 ~ {Item:{id:\"minecraft:" + item + "\",count:1,components:{\"minecraft:potion_contents\":"
            + "{custom_effects:[{id:\"" + eid + "\",amplifier:" + (level - 1) + ",duration:" + ticks + "}]}}}}");
        announce(s, p, v, "threw a " + (kind.equals("linger") ? "lingering" : "splash") + " potion of " + pretty(eid) + " " + ROMAN[level]);
        return true;
    }

    // ------------------------------------------------------------------ !commands
    private static List<String> customTriggers(Config c) {
        List<String> out = new ArrayList<>();
        for (String line : c.customCommands) {
            int i = line.indexOf('=');
            if (i > 0) out.add(line.substring(0, i).trim().toLowerCase(Locale.ROOT).replace("!", ""));
        }
        return out;
    }

    private static String resolveName(Config c, String name) {
        Set<String> all = new HashSet<>(Fun.BUILTIN.keySet());
        all.addAll(Fun.FAN.keySet());
        all.addAll(customTriggers(c));
        all.add("give");
        all.add("help");
        all.add("credits");
        all.add("specials");
        all.addAll(Heart.CMDS.keySet());
        if (all.contains(name)) return name;
        if (c.typoTolerance <= 0) return null;
        Fuzzy.Match m = Fuzzy.best(name, all, c.typoTolerance);
        return m == null ? null : m.key();
    }

    private static void command(MinecraftServer s, ServerPlayerEntity p, Viewer v, String body) {
        Config c = Config.get();
        String[] parts = body.split("\\s+");
        String typed = parts[0].replaceAll("[^a-z0-9_]", "");
        if (typed.isEmpty()) return;
        String name = resolveName(c, typed);
        if (name == null || c.disabledCommands.contains(name)) return;

        if (name.equals("help")) {
            if (REPEAT || !ready(c, "help", 15)) return;
            List<String> names = new ArrayList<>(Fun.BUILTIN.keySet());
            names.removeAll(c.disabledCommands);
            s.getPlayerManager().broadcast(Text.literal("Commands: !" + String.join(" !", names)
                + " !give <item> | splash <effect> | <mob> | <block> | 400 tnt | \u2605 fan club: !" + String.join(" !", Fun.FAN.keySet())
                + " | \u2665 Heart Me: !" + String.join(" !", Heart.CMDS.keySet()) + " | !credits").formatted(Formatting.GRAY), false);
            return;
        }
        if (name.equals("credits") || name.equals("specials")) {
            if (REPEAT) return;
            int n = c.heartCredits.getOrDefault(v.id(), 0);
            s.getPlayerManager().broadcast(Text.literal(v.nick() + " has " + n + " special \u2665 uses left. Send Heart Me for " + c.heartUsesPerGift + " more!")
                .formatted(Formatting.LIGHT_PURPLE), false);
            return;
        }
        if (name.equals("give")) {
            if (parts.length > 1) giveFromWords(s, p, v, new ArrayList<>(Arrays.asList(parts).subList(1, parts.length)));
            return;
        }

        // ---- Heart Me special events ----
        if (c.heartEnabled && Heart.CMDS.containsKey(name)) {
            boolean free = !c.heartRequireGift || (v.fan() && c.fansUseHeartCommands);
            int credits = c.heartCredits.getOrDefault(v.id(), 0);
            boolean can = free || credits > 0 || (REPEAT && PAID);
            if (can) {
                if (!ready(c, "cmd:" + v.id(), c.heartCooldownSeconds)) return;
                int left = credits;
                if (!REPEAT && !free) {
                    left = credits - 1;
                    if (left <= 0) c.heartCredits.remove(v.id()); else c.heartCredits.put(v.id(), left);
                    PAID = true;
                    Config.save();
                }
                playHeart(s, p, name);
                announce(s, p, v, "used \u2665 !" + name + (free ? "" : " (" + left + " left)"));
                return;
            }
            String free1 = custom(c, name) != null ? "x" : null;
            if (free1 == null && Fun.BUILTIN.get(name) == null) {      // no free version exists
                if (!REPEAT && ready(c, "tease:" + v.id(), 30)) {
                    s.getPlayerManager().broadcast(Text.literal(v.nick() + " tried !" + name + " - send a Heart Me gift to unlock it! \u2665")
                        .formatted(Formatting.GRAY), false);
                }
                return;
            }
            // otherwise fall through to the free version below
        }

        String[] cmds = custom(c, name);
        if (cmds == null) cmds = Fun.BUILTIN.get(name);
        if (cmds == null) cmds = Fun.FAN.get(name);
        if (cmds == null) return;

        boolean fanOnly = Fun.FAN.containsKey(name) || c.fanOnlyCommands.contains(name);
        if (fanOnly && !v.fan()) {
            if (!REPEAT && ready(c, "tease:" + v.id(), 30)) {
                s.getPlayerManager().broadcast(Text.literal(v.nick() + " tried !" + name + " - fan club only! \u2605").formatted(Formatting.GRAY), false);
            }
            return;
        }
        if (!ready(c, "cmd:" + v.id(), v.fan() ? c.fanCommandCooldownSeconds : c.commandCooldownSeconds)) return;
        for (String cmd : cmds) run(s, p, cmd);
        announce(s, p, v, "used !" + name);
    }

    private static String[] custom(Config c, String name) {
        for (String line : c.customCommands) {
            int i = line.indexOf('=');
            if (i <= 0) continue;
            if (!line.substring(0, i).trim().toLowerCase(Locale.ROOT).replace("!", "").equals(name)) continue;
            List<String> out = new ArrayList<>();
            for (String r : line.substring(i + 1).split(";")) {
                r = r.trim();
                if (r.startsWith("/")) r = r.substring(1);
                if (!r.isEmpty()) out.add(r);
            }
            return out.toArray(new String[0]);
        }
        return null;
    }

    /** Runs a vanilla command as this player at their position. Only built-in or streamer-defined text gets here. */
    private static void run(MinecraftServer s, ServerPlayerEntity p, String cmd) {
        ServerCommandSource src = p.getCommandSource().withLevel(4).withSilent();
        if (!Config.get().debug) src = src.withOutput(CommandOutput.DUMMY);   // no red error spam in chat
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

    private static boolean partlyValid(ParseResults<ServerCommandSource> r) {
        return !r.getReader().canRead() && r.getExceptions().isEmpty();
    }
    private static boolean fullyValid(ParseResults<ServerCommandSource> r) {
        return partlyValid(r) && r.getContext().getCommand() != null;
    }

    /** Word that Minecraft itself would accept at this spot and that is closest to what they typed. */
    private static String nearest(CommandDispatcher<ServerCommandSource> d, ServerCommandSource src, String prefix, String word, int level) {
        try {
            Suggestions sg = d.getCompletionSuggestions(d.parse(prefix, src)).get(300, TimeUnit.MILLISECONDS);
            Map<String, String> cand = new HashMap<>();
            for (Suggestion x : sg.getList()) {
                String txt = x.getText();
                if (txt.isEmpty() || "@~^<".indexOf(txt.charAt(0)) >= 0) continue;
                cand.put(clean(txt), txt);
            }
            String w = clean(word);
            if (cand.containsKey(w)) return cand.get(w);
            Fuzzy.Match m = Fuzzy.best(w, cand.keySet(), level);
            return m == null ? null : cand.get(m.key());
        } catch (Exception e) {
            return null;
        }
    }

    /** Returns a command Minecraft accepts (fixing typos word by word), or null if it can't be fixed. */
    private static String autocorrect(MinecraftServer s, ServerCommandSource src, String cmd, int level) {
        CommandDispatcher<ServerCommandSource> d = s.getCommandManager().getDispatcher();
        if (fullyValid(d.parse(cmd, src))) return cmd;
        if (level <= 0) return null;
        String[] tok = cmd.trim().split("\\s+");
        if (tok.length > 14) return null;
        List<String> out = new ArrayList<>();
        int fixes = 0;
        for (String t : tok) {
            String attempt = String.join(" ", out) + (out.isEmpty() ? "" : " ") + t;
            if (partlyValid(d.parse(attempt, src))) { out.add(t); continue; }
            String fixed = null;
            if (fixes < 6 && t.matches("[A-Za-z_:.]{3,}")) {
                fixed = nearest(d, src, String.join(" ", out) + (out.isEmpty() ? "" : " "), t, level);
            }
            if (fixed == null) return null;
            fixes++;
            out.add(fixed);
        }
        String result = String.join(" ", out);
        return fullyValid(d.parse(result, src)) ? result : null;
    }

    /** A viewer typed /something. Runs as the streamer (at the configured permission level). */
    private static void rawCommand(MinecraftServer s, ServerPlayerEntity p, Viewer v, String cmd) {
        Config c = Config.get();
        cmd = cmd.replaceAll("\\s+", " ").trim();
        if (cmd.isEmpty()) return;
        // phone keyboards capitalise things: lowercase it all unless the command carries quoted text
        int sp = cmd.indexOf(' ');
        String head = (sp < 0 ? cmd : cmd.substring(0, sp)).toLowerCase(Locale.ROOT);
        String tail = sp < 0 ? "" : cmd.substring(sp);
        if (!(tail.contains("\"") || tail.contains("'"))) tail = tail.toLowerCase(Locale.ROOT);
        cmd = head + tail;

        // "/give netheire chestplat 5" (no target) -> friendly give with typo fixing
        String[] t0 = cmd.split(" ");
        if (t0.length >= 2 && !t0[1].startsWith("@")
            && (t0[0].equals("give") || (c.typoTolerance > 0 && t0[0].length() >= 4 && Fuzzy.dist(t0[0], "give") <= 1))) {
            if (giveFromWords(s, p, v, Arrays.asList(t0).subList(1, t0.length))) return;
        }

        ServerCommandSource src = p.getCommandSource().withLevel(Math.max(1, Math.min(4, c.rawCommandLevel))).withSilent();
        if (c.autoCorrectSlash) {
            String fixed = autocorrect(s, src, cmd, c.typoTolerance);
            if (fixed == null) {
                if (c.debug) p.sendMessage(Text.literal("[TikTok] couldn't understand /" + cmd).formatted(Formatting.GRAY), false);
                return;
            }
            cmd = fixed;
        }

        String why = checkRaw(c, cmd);
        if (why != null) {
            if (c.debug) p.sendMessage(Text.literal("[TikTok] refused /" + cmd + " (" + why + ")").formatted(Formatting.GRAY), false);
            return;
        }
        if (!ready(c, "raw:" + v.id(), v.fan() ? Math.min(c.rawCommandCooldownSeconds, c.fanCommandCooldownSeconds) : c.rawCommandCooldownSeconds)) return;
        s.getCommandManager().executeWithPrefix(src, cmd);
        announce(s, p, v, "ran /" + (cmd.length() > 60 ? cmd.substring(0, 60) + "..." : cmd));
    }

    // ------------------------------------------------------------------ chunk changes
    private static boolean startChunk(ServerPlayerEntity p, Block block) {
        if (!RECENT_CHUNKS.add(p.getServerWorld().getRegistryKey().getValue() + "/" + new ChunkPos(p.getBlockPos()))) return true;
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
        if (REPEAT) return true;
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

    private static void announce(MinecraftServer s, ServerPlayerEntity p, Viewer v, String what) {
        Text name = v.fan()
            ? Text.literal("\u2605 " + v.nick()).formatted(Formatting.GOLD, Formatting.BOLD)
            : Text.literal(v.nick()).formatted(Formatting.YELLOW, Formatting.BOLD);
        Text msg = name.copy().append(Text.literal(" " + what).formatted(Formatting.WHITE));
        if (!REPEAT) { s.getPlayerManager().broadcast(msg, false); ACTED = true; }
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
