package com.example.tiktoklive;

import java.util.LinkedHashMap;
import java.util.Map;

/** Built-in viewer commands (type !name in chat). They run as vanilla commands at the streamer's position. */
final class Fun {
    static final Map<String, String[]> BUILTIN = new LinkedHashMap<>();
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
        put("steal", "item replace entity @s weapon.mainhand with minecraft:air");
        put("blind", "effect give @s minecraft:blindness 8 0");
        put("dizzy", "effect give @s minecraft:nausea 15 0");
        put("freeze", "effect give @s minecraft:slowness 8 6", "effect give @s minecraft:mining_fatigue 8 3");
        put("hiss", "playsound minecraft:entity.creeper.primed master @s ~ ~ ~ 2 1");
        put("boo", "title @s title {\"text\":\"BOO!\",\"color\":\"red\",\"bold\":true}",
            "playsound minecraft:entity.enderman.scream master @s ~ ~ ~ 2 0.7", "effect give @s minecraft:darkness 5 0");
        put("kill", "kill @s");
    }
    private Fun() {}
}
