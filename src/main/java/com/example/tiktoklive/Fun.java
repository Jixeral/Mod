package com.example.tiktoklive;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Built-in viewer commands (type !name in chat). They run as vanilla commands at the streamer's position. */
final class Fun {
    static final Map<String, String[]> BUILTIN = new LinkedHashMap<>();
    /** Fan-club-only commands. */
    static final Map<String, String[]> FAN = new LinkedHashMap<>();
    private static void put(String name, String... cmds) { BUILTIN.put(name, cmds); }

    private static String fw(String pos) {
        return "summon minecraft:firework_rocket " + pos + " {LifeTime:20,FireworksItem:{id:\"minecraft:firework_rocket\",count:1,"
            + "components:{\"minecraft:fireworks\":{explosions:[{shape:\"large_ball\",colors:[I;16711680,16776960,65280],"
            + "fade_colors:[I;16777215],has_trail:true,has_twinkle:true}],flight_duration:1}}}}";
    }

    static {
        // --- world ---
        put("day", "time set day");
        put("night", "time set night");
        put("rain", "weather rain 6000");
        put("thunder", "weather thunder 6000");
        put("sun", "weather clear 6000");
        put("lightning", "summon minecraft:lightning_bolt ~ ~ ~");
        put("storm", "summon minecraft:lightning_bolt ~4 ~ ~3", "summon minecraft:lightning_bolt ~-5 ~ ~2",
            "summon minecraft:lightning_bolt ~2 ~ ~-6", "summon minecraft:lightning_bolt ~-3 ~ ~-4",
            "summon minecraft:lightning_bolt ~6 ~ ~-1");
        put("fireworks", fw("~ ~1 ~"), fw("~2 ~1 ~1"), fw("~-2 ~1 ~-1"));
        put("sheep", "summon minecraft:sheep ~ ~ ~ {CustomName:'\"jeb_\"'}");
        put("chickens", "summon minecraft:chicken ~1 ~6 ~", "summon minecraft:chicken ~-1 ~6 ~", "summon minecraft:chicken ~ ~6 ~1",
            "summon minecraft:chicken ~ ~6 ~-1", "summon minecraft:chicken ~2 ~7 ~2", "summon minecraft:chicken ~-2 ~7 ~-2",
            "summon minecraft:chicken ~2 ~7 ~-2", "summon minecraft:chicken ~-2 ~7 ~2");

        // --- helpful ---
        put("heal", "effect give @s minecraft:instant_health 1 5", "effect give @s minecraft:regeneration 10 2");
        put("feed", "effect give @s minecraft:saturation 5 10");
        put("xp", "xp add @s 5 levels");
        put("speed", "effect give @s minecraft:speed 30 3");
        put("god", "effect give @s minecraft:resistance 15 4", "effect give @s minecraft:regeneration 15 3");
        put("moon", "effect give @s minecraft:jump_boost 30 4", "effect give @s minecraft:slow_falling 30 0");
        put("glow", "effect give @s minecraft:glowing 30 0");
        put("water", "execute if block ~ ~2 ~ minecraft:air run setblock ~ ~2 ~ minecraft:water");
        put("totem", "give @s minecraft:totem_of_undying 1");
        put("food", "give @s minecraft:cooked_beef 16");
        put("diamonds", "give @s minecraft:diamond 5");
        put("horse", "summon minecraft:horse ~ ~ ~ {Tame:1b,SaddleItem:{id:\"minecraft:saddle\",count:1}}");
        put("gear", "item replace entity @s armor.head with minecraft:iron_helmet",
            "item replace entity @s armor.chest with minecraft:iron_chestplate",
            "item replace entity @s armor.legs with minecraft:iron_leggings",
            "item replace entity @s armor.feet with minecraft:iron_boots");
        put("giant", "attribute @s minecraft:generic.scale base set 3");
        put("tiny", "attribute @s minecraft:generic.scale base set 0.3");
        put("normal", "attribute @s minecraft:generic.scale base set 1");

        // --- trolling ---
        put("hurt", "damage @s 4 minecraft:generic");
        put("fire", "execute if block ~ ~ ~ minecraft:air run setblock ~ ~ ~ minecraft:fire");
        put("lava", "execute if block ~ ~2 ~ minecraft:air run setblock ~ ~2 ~ minecraft:lava");
        put("launch", "effect give @s minecraft:levitation 3 12");
        put("tp", "spreadplayers ~ ~ 50 300 false @s");
        put("bomb", "summon minecraft:tnt ~ ~ ~ {fuse:50}");
        put("anvil", "summon minecraft:falling_block ~ ~8 ~ {BlockState:{Name:\"minecraft:anvil\"},HurtEntities:1b,FallHurtAmount:2.0f,FallHurtMax:40,Time:1}");
        put("cobweb", "fill ~-1 ~ ~-1 ~1 ~2 ~1 minecraft:cobweb replace minecraft:air");
        put("cage", "fill ~-2 ~-1 ~-2 ~2 ~3 ~2 minecraft:glass outline");
        put("web", "setblock ~ ~ ~ minecraft:cobweb", "setblock ~ ~1 ~ minecraft:cobweb", "setblock ~1 ~ ~ minecraft:cobweb", "setblock ~-1 ~ ~ minecraft:cobweb", "setblock ~ ~ ~1 minecraft:cobweb", "setblock ~ ~ ~-1 minecraft:cobweb");
        put("steal", "item replace entity @s weapon.mainhand with minecraft:air");
        put("blind", "effect give @s minecraft:blindness 8 0");
        put("dizzy", "effect give @s minecraft:nausea 15 0");
        put("freeze", "effect give @s minecraft:slowness 8 6", "effect give @s minecraft:mining_fatigue 8 3");
        put("hiss", "playsound minecraft:entity.creeper.primed master @s ~ ~ ~ 2 1");
        put("boo", "title @s title {\"text\":\"BOO!\",\"color\":\"red\",\"bold\":true}",
            "playsound minecraft:entity.enderman.scream master @s ~ ~ ~ 2 0.7", "effect give @s minecraft:darkness 5 0");
        put("kill", "kill @s");

        // ================= FAN CLUB ONLY =================
        FAN.put("nuke", new String[]{
            "title @s title {\"text\":\"\u2622 NUKE INCOMING \u2622\",\"color\":\"red\",\"bold\":true}",
            "playsound minecraft:entity.wither.spawn master @s ~ ~ ~ 3 0.5",
            "summon minecraft:creeper ~18 ~ ~18 {ignited:1b,Fuse:100,ExplosionRadius:12b,powered:1b,NoAI:1b,Invulnerable:1b,CustomName:'\"NUKE\"'}"});

        List<String> air = new ArrayList<>();
        for (int i = -6; i <= 6; i++) {
            air.add("summon minecraft:tnt ~" + (i * 3) + " ~30 ~" + ((i % 2 == 0) ? 4 : -4) + " {fuse:" + (50 + Math.abs(i) * 4) + "}");
        }
        FAN.put("airstrike", air.toArray(new String[0]));

        List<String> met = new ArrayList<>();
        int[][] mp = {{6, 4}, {-5, 7}, {9, -3}, {-8, -6}, {2, -9}, {0, 5}, {-3, 2}, {7, 8}};
        for (int[] q : mp) {
            met.add("summon minecraft:falling_block ~" + q[0] + " ~35 ~" + q[1]
                + " {BlockState:{Name:\"minecraft:magma_block\"},Time:1,HurtEntities:1b,FallHurtAmount:3.0f,FallHurtMax:60,DropItem:0b}");
        }
        FAN.put("meteors", met.toArray(new String[0]));

        List<String> horde = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI * 2 / 24;
            horde.add("summon minecraft:zombie ~" + Math.round(Math.cos(a) * 9) + " ~1 ~" + Math.round(Math.sin(a) * 9)
                + " {CustomName:'\"Fan Zombie\"'}");
        }
        FAN.put("horde", horde.toArray(new String[0]));

        List<String> apoc = new ArrayList<>();
        apoc.add("time set midnight");
        apoc.add("weather thunder 6000");
        apoc.add("title @s title {\"text\":\"THE END IS NIGH\",\"color\":\"dark_red\",\"bold\":true}");
        apoc.add("summon minecraft:lightning_bolt ~5 ~ ~5");
        apoc.add("summon minecraft:lightning_bolt ~-5 ~ ~5");
        apoc.add("summon minecraft:lightning_bolt ~5 ~ ~-5");
        apoc.add("summon minecraft:lightning_bolt ~-5 ~ ~-5");
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI * 2 / 8;
            apoc.add("summon minecraft:skeleton ~" + Math.round(Math.cos(a) * 7) + " ~1 ~" + Math.round(Math.sin(a) * 7));
        }
        FAN.put("apocalypse", apoc.toArray(new String[0]));

        FAN.put("boss", new String[]{
            "title @s title {\"text\":\"FAN CLUB BOSS\",\"color\":\"gold\",\"bold\":true}",
            "summon minecraft:wither ~10 ~ ~10 {CustomName:'\"Fan Club Boss\"'}",
            "give @s minecraft:totem_of_undying 1"});
        FAN.put("rich", new String[]{"give @s minecraft:diamond 32", "give @s minecraft:emerald 32",
            "give @s minecraft:gold_ingot 32", "give @s minecraft:netherite_ingot 4"});
        FAN.put("blessing", new String[]{"effect give @s minecraft:instant_health 1 10", "effect give @s minecraft:absorption 60 4",
            "effect give @s minecraft:regeneration 30 3", "give @s minecraft:enchanted_golden_apple 2", "give @s minecraft:totem_of_undying 1"});
        FAN.put("curse", new String[]{"effect give @s minecraft:wither 8 1", "effect give @s minecraft:blindness 6 0",
            "effect give @s minecraft:slowness 10 2", "effect give @s minecraft:nausea 10 0"});
        FAN.put("kaiju", new String[]{"attribute @s minecraft:generic.scale base set 6", "effect give @s minecraft:strength 60 3",
            "effect give @s minecraft:resistance 60 2",
            "title @s title {\"text\":\"KAIJU\",\"color\":\"green\",\"bold\":true}"});
        FAN.put("elytra", new String[]{"give @s minecraft:elytra 1", "give @s minecraft:firework_rocket 64",
            "effect give @s minecraft:slow_falling 60 0"});
        FAN.put("godmode", new String[]{"effect give @s minecraft:resistance 60 5", "effect give @s minecraft:regeneration 60 4",
            "effect give @s minecraft:strength 60 3", "effect give @s minecraft:speed 60 3",
            "effect give @s minecraft:fire_resistance 60 0", "effect give @s minecraft:water_breathing 60 0"});
        FAN.put("creeperparty", new String[]{"summon minecraft:creeper ~6 ~ ~0 {powered:1b}", "summon minecraft:creeper ~-6 ~ ~0 {powered:1b}",
            "summon minecraft:creeper ~0 ~ ~6 {powered:1b}", "summon minecraft:creeper ~0 ~ ~-6 {powered:1b}",
            "summon minecraft:creeper ~5 ~ ~5", "summon minecraft:creeper ~-5 ~ ~-5"});

        List<String> show = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI * 2 / 8;
            show.add(fw("~" + Math.round(Math.cos(a) * 5) + " ~1 ~" + Math.round(Math.sin(a) * 5)));
        }
        FAN.put("fireworkshow", show.toArray(new String[0]));

        List<String> rb = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI * 2 / 10;
            rb.add("summon minecraft:sheep ~" + Math.round(Math.cos(a) * 4) + " ~1 ~" + Math.round(Math.sin(a) * 4) + " {CustomName:'\"jeb_\"'}");
        }
        FAN.put("rainbow", rb.toArray(new String[0]));
    }
    private Fun() {}
}
