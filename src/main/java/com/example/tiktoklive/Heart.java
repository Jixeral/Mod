package com.example.tiktoklive;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/** "Heart Me" special events. Each one is a timed list of vanilla commands run as the target player. */
final class Heart {
    record Step(int delay, String cmd) {}
    record Ctx(String name, int[] uuid, double x, double y, double z, String dim, Random rng, Supplier<String> randomMob) {}

    static final class B {
        final List<Step> l = new ArrayList<>();
        B at(int t, String... cmds) { for (String c : cmds) l.add(new Step(t, c)); return this; }
        B every(int from, int to, int gap, IntFunction<String> f) { for (int t = from; t <= to; t += gap) l.add(new Step(t, f.apply(t))); return this; }
    }

    static final Map<String, BiConsumer<Ctx, B>> CMDS = new LinkedHashMap<>();
    private static final Map<String, BiConsumer<Ctx, B>> SAFE = new HashMap<>();   // extra protection when safe mode is on
    private static void reg(String n, BiConsumer<Ctx, B> f) { CMDS.put(n, f); }
    private static void safe(String n, BiConsumer<Ctx, B> f) { SAFE.put(n, f); }

    static List<Step> build(String name, Ctx c, boolean safeMode) {
        B b = new B();
        if (safeMode && SAFE.containsKey(name)) SAFE.get(name).accept(c, b);   // protection first
        CMDS.get(name).accept(c, b);
        return b.l;
    }

    // ---------- helpers ----------
    private static String T(String text, String color) { return "title @s title {\"text\":\"" + text + "\",\"color\":\"" + color + "\",\"bold\":true}"; }
    private static String P(String sound, double vol, double pitch) { return "playsound minecraft:" + sound + " master @a ~ ~ ~ " + vol + " " + pitch; }
    private static String j(Random r, double range) { return String.format(Locale.ROOT, "%.2f", (r.nextDouble() * 2 - 1) * range); }
    private static String eff(String id, int sec, int amp) { return "effect give @s minecraft:" + id + " " + sec + " " + amp + " true"; }
    private static String scale(double v) { return "attribute @s minecraft:generic.scale base set " + v; }
    private static void ring(B b, int t, String id, int n, int radius, String nbt) {
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            b.at(t, "summon minecraft:" + id + " ~" + Math.round(Math.cos(a) * radius) + " ~1 ~" + Math.round(Math.sin(a) * radius) + (nbt.isEmpty() ? "" : " " + nbt));
        }
    }
    private static void ringId(B b, String fullId, int n, int radius, int y) {
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            b.at(0, "summon " + fullId + " ~" + Math.round(Math.cos(a) * radius) + " ~" + y + " ~" + Math.round(Math.sin(a) * radius));
        }
    }
    /** Takes the item out of a player slot and tosses it away as an item entity (nothing is destroyed). */
    private static void yoink(B b, int t, String nbtSlot, String slotName, String motion) {
        String has = "execute if data entity @s Inventory[{Slot:" + nbtSlot + "}] run ";
        b.at(t, has + "summon minecraft:item ~ ~1.4 ~ {Item:{id:\"minecraft:barrier\",count:1},Tags:[\"tt_loot\"],PickupDelay:40s,Motion:" + motion + "}",
            has + "data modify entity @e[type=minecraft:item,tag=tt_loot,limit=1,sort=nearest] Item set from entity @s Inventory[{Slot:" + nbtSlot + "}]",
            has + "item replace entity @s " + slotName + " with minecraft:air",
            "tag @e[type=minecraft:item,tag=tt_loot] remove tt_loot");
    }

    static {
        // ======================= CONTROL / TRANSPORT =======================
        reg("abduct", (c, b) -> {
            b.at(0, T("ABDUCTED!", "green"), P("block.beacon.activate", 3, 0.6),
                "summon minecraft:armor_stand ~ ~13 ~ {Invisible:1b,NoGravity:1b,Marker:1b,Tags:[\"tt_ufo\"],ArmorItems:[{},{},{},{id:\"minecraft:beacon\",count:1}]}",
                eff("levitation", 4, 4));
            b.every(0, 80, 4, t -> "particle minecraft:end_rod ~ ~ ~ 0.4 5 0.4 0.02 25");
            b.at(85, "spreadplayers ~ ~ 100 500 false @s", eff("slow_falling", 15, 0), "kill @e[type=minecraft:armor_stand,tag=tt_ufo]");
        });
        safe("abduct", (c, b) -> b.at(0, eff("slow_falling", 12, 0), eff("resistance", 12, 4)));

        reg("kidnap", (c, b) -> {
            b.at(0, "summon minecraft:marker ~ 252 ~ {Tags:[\"tt_room\"]}", "fill ~-3 250 ~-3 ~3 255 ~3 minecraft:glass hollow",
                "setblock ~2 251 ~2 minecraft:lantern", T("KIDNAPPED", "dark_red"), "tp @s ~ 251 ~");
            b.at(590, eff("slow_falling", 30, 0));
            b.at(600, "execute at @e[type=minecraft:marker,tag=tt_room] run fill ~-3 ~-2 ~-3 ~3 ~3 ~3 minecraft:air", "kill @e[type=minecraft:marker,tag=tt_room]");
        });
        reg("mini", (c, b) -> b.at(0, scale(0.5), T("MINI", "aqua")).at(1200, scale(1)));
        reg("giant", (c, b) -> b.at(0, scale(8), T("GIANT", "red"), P("entity.ravager.roar", 2, 0.6)).at(1200, scale(1)));
        reg("baby", (c, b) -> b.at(0, scale(0.3), T("BABY", "light_purple")).at(800, scale(1)));
        reg("yeet", (c, b) -> {
            b.at(0, P("entity.firework_rocket.launch", 2, 0.7), "effect give @s minecraft:levitation 2 40 true", T("YEET!", "yellow"));
        });
        safe("yeet", (c, b) -> b.at(0, eff("slow_falling", 25, 0)));
        reg("freeze", (c, b) -> b.at(0, T("FROZEN", "aqua"), eff("slowness", 8, 255), eff("jump_boost", 8, 128), "particle minecraft:snowflake ~ ~1 ~ 0.4 0.8 0.4 0.02 60"));
        reg("spin", (c, b) -> b.at(0, T("SPIN!", "gold")).every(0, 100, 1, t -> "tp @s ~ ~ ~ ~18 ~"));
        reg("invert", (c, b) -> {   // real control inversion needs client code; this flips your view around & makes you dizzy
            b.at(0, T("CONTROLS INVERTED", "dark_purple"), eff("nausea", 15, 0));
            b.every(30, 330, 40, t -> "tp @s ~ ~ ~ ~180 ~");
        });
        reg("blind", (c, b) -> b.at(0, eff("blindness", 12, 0), T("BLIND", "dark_gray")));
        reg("levitate", (c, b) -> b.at(0, eff("levitation", 8, 1), T("FLOAT", "white")));
        safe("levitate", (c, b) -> b.at(0, eff("slow_falling", 20, 0)));
        reg("explode", (c, b) -> b.at(0, "summon minecraft:tnt ~ ~ ~ {fuse:1}", T("BOOM", "red")));
        safe("explode", (c, b) -> b.at(0, eff("resistance", 6, 4), eff("slow_falling", 15, 0)));
        reg("jail", (c, b) -> {
            String[] walls = {"~-2 ~ ~-2 ~2 ~3 ~-2", "~-2 ~ ~2 ~2 ~3 ~2", "~-2 ~ ~-2 ~-2 ~3 ~2", "~2 ~ ~-2 ~2 ~3 ~2", "~-2 ~4 ~-2 ~2 ~4 ~2"};
            b.at(0, T("JAILED", "gray"), P("block.iron_door.close", 2, 0.7));
            for (String w : walls) b.at(0, "fill " + w + " minecraft:glass replace minecraft:air");
            for (String w : walls) b.at(400, "fill " + w + " minecraft:air replace minecraft:glass");
        });
        reg("launch", (c, b) -> {
            b.at(0, T("CANNON!", "red"), P("entity.generic.explode", 2, 1), "particle minecraft:explosion ~ ~1 ~ 0 0 0 0 1");
            b.every(2, 50, 2, t -> "execute if block ^ ^0.6 ^1.8 minecraft:air if block ^ ^1.6 ^1.8 minecraft:air run tp @s ^ ^0.5 ^1.8");
        });
        safe("launch", (c, b) -> b.at(0, eff("slow_falling", 20, 0)));
        reg("swap", (c, b) -> {
            String sel = "@e[type=!minecraft:player,type=!minecraft:marker,type=!minecraft:item,distance=..40,limit=1,sort=random]";
            b.at(0, "execute if entity " + sel + " run tag " + sel + " add tt_swap", "summon minecraft:marker ~ ~ ~ {Tags:[\"tt_p\"]}",
                "execute at @e[tag=tt_swap,limit=1] run summon minecraft:marker ~ ~ ~ {Tags:[\"tt_m\"]}",
                "execute if entity @e[type=minecraft:marker,tag=tt_m] run tp @s @e[type=minecraft:marker,tag=tt_m,limit=1]",
                "execute if entity @e[type=minecraft:marker,tag=tt_m] run tp @e[tag=tt_swap,limit=1] @e[type=minecraft:marker,tag=tt_p,limit=1]",
                "kill @e[type=minecraft:marker,tag=tt_p]", "kill @e[type=minecraft:marker,tag=tt_m]", "tag @e[tag=tt_swap] remove tt_swap",
                T("SWAPPED", "light_purple"));
        });
        reg("clone", (c, b) -> b.at(0, T("CLONE", "green"), "summon minecraft:zombie ~2 ~ ~ {CustomName:'\"" + c.name() + "\"',CustomNameVisible:1b,PersistenceRequired:1b,"
            + "ArmorItems:[{},{},{},{id:\"minecraft:player_head\",count:1,components:{\"minecraft:profile\":\"" + c.name() + "\"}}],ArmorDropChances:[0.0f,0.0f,0.0f,0.0f]}"));
        reg("invisible", (c, b) -> b.at(0, eff("invisibility", 60, 0), T("INVISIBLE", "gray")));
        reg("slippery", (c, b) -> {   // approximated: you keep sliding forward
            b.at(0, T("SLIPPERY", "aqua"));
            b.every(0, 100, 1, t -> "execute if block ^ ^0.5 ^0.4 minecraft:air run tp @s ^ ^ ^0.4");
            b.every(0, 100, 10, t -> "particle minecraft:snowflake ~ ~0.2 ~ 0.3 0 0.3 0.01 8");
        });
        reg("slow", (c, b) -> b.at(0, eff("slowness", 15, 5), T("SLOWWW", "gray")));
        reg("fast", (c, b) -> b.at(0, eff("speed", 20, 9), eff("jump_boost", 20, 2), T("ZOOM", "yellow")));
        reg("gravity", (c, b) -> b.at(0, "attribute @s minecraft:generic.gravity base set 0.02", T("LOW GRAVITY", "light_purple")).at(800, "attribute @s minecraft:generic.gravity base set 0.08"));
        reg("ragdoll", (c, b) -> {
            b.at(0, T("RAGDOLL", "red"), eff("nausea", 6, 0));
            b.every(0, 80, 3, t -> "tp @s ~" + j(c.rng(), 0.25) + " ~0.15 ~" + j(c.rng(), 0.25) + " ~" + j(c.rng(), 40) + " ~" + j(c.rng(), 30));
        });

        // ======================= FUNNY / ANNOYING =======================
        reg("chicken", (c, b) -> {
            b.at(0, scale(0.45), T("BAWK!", "yellow"), "execute unless items entity @s armor.head * run item replace entity @s armor.head with minecraft:chicken");
            b.every(10, 500, 40, t -> P("entity.chicken.ambient", 2, 1));
            b.every(60, 480, 120, t -> "summon minecraft:item ~ ~ ~ {Item:{id:\"minecraft:egg\",count:1}}");
            b.at(600, scale(1), "execute if items entity @s armor.head minecraft:chicken run item replace entity @s armor.head with minecraft:air");
        });
        reg("pig", (c, b) -> {
            b.at(0, scale(0.6), T("OINK!", "light_purple"), "execute unless items entity @s armor.head * run item replace entity @s armor.head with minecraft:porkchop");
            b.every(10, 500, 40, t -> P("entity.pig.ambient", 2, 1));
            b.at(600, scale(1), "execute if items entity @s armor.head minecraft:porkchop run item replace entity @s armor.head with minecraft:air");
        });
        reg("noob", (c, b) -> {
            b.at(0, T("NOOB", "dark_green"));
            for (String[] s : new String[][]{{"head", "helmet"}, {"chest", "chestplate"}, {"legs", "leggings"}, {"feet", "boots"}})
                b.at(0, "execute unless items entity @s armor." + s[0] + " * run item replace entity @s armor." + s[0] + " with minecraft:leather_" + s[1]);
        });
        reg("naked", (c, b) -> {   // armour is tossed on the floor, not deleted
            b.at(0, T("NAKED", "red"));
            yoink(b, 0, "103b", "armor.head", "[0.2,0.3,0.0]"); yoink(b, 0, "102b", "armor.chest", "[-0.2,0.3,0.0]");
            yoink(b, 0, "101b", "armor.legs", "[0.0,0.3,0.2]"); yoink(b, 0, "100b", "armor.feet", "[0.0,0.3,-0.2]");
        });
        reg("thief", (c, b) -> {   // grabs a random item and throws it away from you (not deleted)
            int slot = c.rng().nextInt(36);
            b.at(0, T("THIEF!", "dark_gray"));
            yoink(b, 0, slot + "b", "container." + slot, "[" + j(c.rng(), 0.5) + ",0.4," + j(c.rng(), 0.5) + "]");
        });
        reg("drop", (c, b) -> {
            String has = "execute if data entity @s SelectedItem run ";
            b.at(0, has + "summon minecraft:item ~ ~1.5 ~ {Item:{id:\"minecraft:barrier\",count:1},Tags:[\"tt_loot\"],PickupDelay:40s,Motion:[0.0,0.3,0.0]}",
                has + "data modify entity @e[type=minecraft:item,tag=tt_loot,limit=1,sort=nearest] Item set from entity @s SelectedItem",
                has + "item replace entity @s weapon.mainhand with minecraft:air", "tag @e[type=minecraft:item,tag=tt_loot] remove tt_loot");
        });
        reg("burp", (c, b) -> b.at(0, P("entity.player.burp", 3, 0.6)));
        reg("scream", (c, b) -> {
            String[] s = {"entity.enderman.scream", "entity.ghast.scream", "entity.fox.screech", "entity.goat.screaming.ambient", "entity.polar_bear.warning"};
            b.at(0, P(s[c.rng().nextInt(s.length)], 3, 1));
        });
        reg("honk", (c, b) -> b.at(0, P("item.goat_horn.sound.0", 4, 1), T("HONK", "gold")));
        reg("vomit", (c, b) -> {
            String[] it = {"rotten_flesh", "spider_eye", "slime_ball", "bone", "dirt", "poisonous_potato", "fermented_spider_eye"};
            b.at(0, eff("nausea", 6, 0), P("entity.generic.eat", 2, 0.5), T("BLEH", "green"));
            for (int i = 0; i < 9; i++)
                b.at(i * 3, "summon minecraft:item ~ ~1.4 ~ {Item:{id:\"minecraft:" + it[c.rng().nextInt(it.length)] + "\",count:" + (1 + c.rng().nextInt(3)) + "},Motion:["
                    + j(c.rng(), 0.25) + ",0.3," + j(c.rng(), 0.25) + "],PickupDelay:20s}");
        });
        reg("disco", (c, b) -> {
            String[] ins = {"harp", "bass", "bell", "flute", "pling", "chime", "xylophone"};
            b.at(0, T("DISCO!", "light_purple"));
            for (int t = 0; t <= 120; t += 4) {
                b.at(t, "tp @s ~ ~ ~ ~40 ~", "playsound minecraft:block.note_block." + ins[c.rng().nextInt(ins.length)] + " master @a ~ ~ ~ 2 " + (0.5 + c.rng().nextDouble() * 1.5),
                    "particle minecraft:note ~ ~2.2 ~ 0.5 0.2 0.5 1 3");
                if (t % 20 == 0) b.at(t, eff("jump_boost", 1, 3));
            }
        });
        reg("head", (c, b) -> {   // can't scale only the head, so: a pumpkin + you grow a bit
            b.at(0, scale(1.4), T("BIG HEAD", "gold"), "execute unless items entity @s armor.head * run item replace entity @s armor.head with minecraft:carved_pumpkin");
            b.at(600, scale(1), "execute if items entity @s armor.head minecraft:carved_pumpkin run item replace entity @s armor.head with minecraft:air");
        });
        reg("drunk", (c, b) -> {
            b.at(0, eff("nausea", 30, 0), T("DRUNK", "yellow"));
            b.every(20, 600, 20, t -> "tp @s ~ ~ ~ ~" + j(c.rng(), 25) + " ~" + j(c.rng(), 10));
        });
        reg("potato", (c, b) -> {   // fills EMPTY slots only
            b.at(0, T("POTATO", "gold"));
            for (int i = 0; i < 36; i++) b.at(0, "execute unless items entity @s container." + i + " * run item replace entity @s container." + i + " with minecraft:potato 16");
        });

        // ======================= SURVIVAL CHAOS =======================
        reg("creeper", (c, b) -> b.at(0, T("SSSSS", "green"), "summon minecraft:creeper ~4 ~ ~0"));
        reg("raid", (c, b) -> {
            b.at(0, T("RAID!", "dark_red"), P("event.raid.horn", 4, 1), "summon minecraft:ravager ~0 ~ ~-10", "summon minecraft:evoker ~-8 ~ ~0");
            ring(b, 0, "pillager", 4, 8, ""); ring(b, 0, "vindicator", 2, 6, "");
        });
        reg("zombie", (c, b) -> { b.at(0, T("ZOMBIE ARMY", "dark_green")); ring(b, 0, "zombie", 15, 8, "{CustomName:'\"Zombie Army\"'}"); });
        reg("warden", (c, b) -> b.at(0, T("WARDEN", "dark_aqua"), "summon minecraft:warden ~ ~ ~9"));
        safe("warden", (c, b) -> b.at(0, eff("resistance", 30, 3)));
        reg("lightning", (c, b) -> b.at(0, "summon minecraft:lightning_bolt ~ ~ ~", "summon minecraft:lightning_bolt ~3 ~ ~", "summon minecraft:lightning_bolt ~-3 ~ ~3"));
        safe("lightning", (c, b) -> b.at(0, eff("resistance", 6, 4), eff("fire_resistance", 10, 0)));
        reg("lava", (c, b) -> {
            b.at(0, T("THE FLOOR IS LAVA", "gold"), "fill ~-1 ~-1 ~-1 ~1 ~-1 ~1 minecraft:lava");
            b.at(160, "fill ~-2 ~-2 ~-2 ~2 ~0 ~2 minecraft:cobblestone replace minecraft:lava");
        });
        safe("lava", (c, b) -> b.at(0, eff("fire_resistance", 20, 0)));
        reg("flood", (c, b) -> {
            b.at(0, T("FLOOD!", "blue"), "fill ~-4 ~ ~-4 ~4 ~3 ~4 minecraft:water replace minecraft:air");
            b.at(400, "fill ~-5 ~ ~-5 ~5 ~4 ~5 minecraft:air replace minecraft:water");
        });
        safe("flood", (c, b) -> b.at(0, eff("water_breathing", 30, 0)));
        reg("meteor", (c, b) -> {
            b.at(0, T("METEOR SHOWER", "red"));
            for (int i = 0; i < 10; i++) b.at(i * 4, "summon minecraft:tnt ~" + j(c.rng(), 9) + " ~30 ~" + j(c.rng(), 9) + " {fuse:90}");
        });
        safe("meteor", (c, b) -> b.at(0, eff("resistance", 15, 4)));
        reg("anvil", (c, b) -> {
            String a = "{BlockState:{Name:\"minecraft:anvil\"},HurtEntities:1b,FallHurtAmount:2.0f,FallHurtMax:40,Time:1}";
            b.at(0, "summon minecraft:falling_block ~ ~8 ~ " + a, "summon minecraft:falling_block ~2 ~10 ~ " + a, "summon minecraft:falling_block ~-2 ~12 ~ " + a);
        });
        safe("anvil", (c, b) -> b.at(0, eff("resistance", 10, 4)));
        reg("earthquake", (c, b) -> {
            b.at(0, T("EARTHQUAKE!", "gold"), P("entity.generic.explode", 1, 0.3));
            for (int t = 0; t <= 120; t += 2)
                b.at(t, "tp @s ~" + j(c.rng(), 0.12) + " ~ ~" + j(c.rng(), 0.12) + " ~" + j(c.rng(), 4) + " ~" + j(c.rng(), 3),
                    "particle minecraft:block minecraft:dirt ~ ~0.2 ~ 1 0.1 1 0.1 6");
        });
        reg("swarm", (c, b) -> {
            b.at(0, T("BEES!", "yellow"));
            for (int i = 0; i < 12; i++)
                b.at(0, "summon minecraft:bee ~" + j(c.rng(), 5) + " ~2 ~" + j(c.rng(), 5) + " {AngerTime:2400,AngryAt:[I;" + c.uuid()[0] + "," + c.uuid()[1] + "," + c.uuid()[2] + "," + c.uuid()[3] + "]}");
        });
        reg("fire", (c, b) -> {
            b.at(0, T("ON FIRE", "red"));
            for (String p : new String[]{"~ ~ ~", "~1 ~ ~", "~-1 ~ ~", "~ ~ ~1", "~ ~ ~-1"}) b.at(0, "execute if block " + p + " minecraft:air run setblock " + p + " minecraft:fire");
        });
        safe("fire", (c, b) -> b.at(0, eff("fire_resistance", 15, 0)));
        reg("void", (c, b) -> {
            b.at(0, T("THE VOID", "dark_purple"), "execute in minecraft:the_end run tp @s 0 110 3000");
            b.at(90, "execute in " + c.dim() + " run tp @s " + String.format(Locale.ROOT, "%.1f %.1f %.1f", c.x(), c.y(), c.z()), eff("slow_falling", 10, 0));
        });
        reg("tnt", (c, b) -> {
            b.at(0, T("TNT!", "red"));
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI * 2 / 12;
                b.at(0, "summon minecraft:tnt ~" + Math.round(Math.cos(a) * 5) + " ~ ~" + Math.round(Math.sin(a) * 5) + " {fuse:" + (60 + c.rng().nextInt(40)) + "}");
            }
        });
        safe("tnt", (c, b) -> b.at(0, eff("resistance", 12, 4)));
        reg("randommob", (c, b) -> b.at(0, T("???", "white"), "summon " + c.randomMob().get() + " ~3 ~ ~3"));
        reg("mobparty", (c, b) -> {
            b.at(0, T("MOB PARTY", "light_purple"));
            for (int i = 0; i < 8; i++) b.at(0, "summon " + c.randomMob().get() + " ~" + j(c.rng(), 6) + " ~1 ~" + j(c.rng(), 6));
        });

        // ======================= EXTRAS =======================
        reg("web", (c, b) -> {
            b.at(0, T("WEB!", "white"), "fill ~-1 ~ ~-1 ~1 ~2 ~1 minecraft:cobweb replace minecraft:air",
                "summon minecraft:cave_spider ~2 ~ ~2", "summon minecraft:cave_spider ~-2 ~ ~2", "summon minecraft:cave_spider ~0 ~ ~-3");
        });
        reg("bounce", (c, b) -> b.at(0, T("BOING", "green"), eff("jump_boost", 25, 9), eff("slow_falling", 25, 0)));
        reg("jockey", (c, b) -> {
            b.at(0, T("JOCKEYS", "gold"));
            for (int i = 0; i < 3; i++) b.at(0, "summon minecraft:chicken ~" + (3 + i) + " ~ ~" + (i * 2 - 2) + " {IsChickenJockey:1b,Passengers:[{id:\"minecraft:zombie\",IsBaby:1b}]}");
        });
        reg("catrain", (c, b) -> {
            b.at(0, T("IT'S RAINING CATS", "gold"));
            for (int i = 0; i < 12; i++) b.at(i * 3, "summon minecraft:cat ~" + j(c.rng(), 6) + " ~14 ~" + j(c.rng(), 6) + " {CustomName:'\"Raining Cat\"'}");
        });
        reg("ghost", (c, b) -> {
            b.at(0, T("BOO", "white"), eff("invisibility", 40, 0), "playsound minecraft:ambient.cave master @s ~ ~ ~ 2 0.7");
            b.every(0, 800, 10, t -> "particle minecraft:soul ~ ~1 ~ 0.3 0.5 0.3 0.02 6");
        });
        reg("treasure", (c, b) -> b.at(0, T("TREASURE", "gold"), "loot give @s loot minecraft:chests/simple_dungeon", "loot give @s loot minecraft:chests/buried_treasure"));
        reg("love", (c, b) -> b.at(0, T("\\u2665 HEART ME \\u2665", "light_purple"), "particle minecraft:heart ~ ~1.5 ~ 1 1 1 0 40",
            eff("regeneration", 10, 2), "give @s minecraft:golden_apple 3", P("entity.player.levelup", 2, 1.5)));
    }
    private Heart() {}
}
