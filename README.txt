v1.2.0
UPDATE: upload the whole project (src, build.gradle, gradle.properties) to GitHub, wait for the green build, swap the jar,
restart Minecraft. For the settings menu also install Mod Menu 11.0.3 and Cloth Config 15.0.140 (Fabric 1.21.1).
Menu: Mods -> TikTok Live Chat Control -> config button.

VIEWER CHAT
  <mob>  <block>  "x3 zombie"  "400 tnt"  "splash poison"  "splash speed 4"  "linger slowness"
  !day !night !rain !thunder !sun !lightning !storm !fireworks !sheep !chickens
  !heal !feed !xp !speed !god !moon !glow !water !totem !food !diamonds !horse !gear !giant !tiny !normal
  !hurt !fire !lava !launch !tp !bomb !anvil !cobweb !cage !steal !blind !dizzy !freeze !hiss !boo
  !give <item> [n]   !help        (!kill is disabled by default)
STREAMER: /tiktok commands | status | undo | clear | pause | resume | test <text>

v1.2.1: viewers can type real /commands (e.g. /give @s diamond 5, /summon creeper, /effect give @s speed 30 3).
They run as YOU at permission level 2. Dangerous ones are blocked by default (stop, op, ban, function, reload, say, tellraw, title...).
Edit in Mod Menu -> Slash Commands, or: /tiktok blacklist slash add <cmd> | /tiktok whitelist slash add <cmd> | /tiktok slash false

v1.3.0
 * Menu keybind: Options > Controls > Key Binds > "TikTok Live Chat" (default K, rebindable). Needs Cloth Config.
 * Typo fixing for mobs, blocks, items, effects, !commands and /commands ("give netheire chestplat" works). /tiktok set typo 0-3
 * Bigger limits + per-mob limits (/tiktok limit set zombie 50) + /tiktok set spawnrate
 * Fan club: gold-star names, faster cooldowns, bigger limits, fan-only mobs (wither, warden) and !nuke !airstrike !meteors
   !horde !apocalypse !boss !rich !blessing !curse !kaiju !elytra !godmode !creeperparty !fireworkshow !rainbow
   /tiktok fan user add <handle>   /tiktok testfan <text>   /tiktok debug true (shows each viewer's badges)

v1.4.0
 * Multiplayer: friends joining via Essential/LAN are hit too (/tiktok target all|streamer|random). Only the host can use /tiktok.
   "!abduct Steve" aims a command at one player. The mod only needs to be installed on the HOST.
 * Heart Me gift: each gift unlocks special !commands (/tiktok heart add <handle> <uses>, /tiktok testgift Heart Me).
   !credits shows uses left. Fan club members can use them free. Safe mode adds slow-falling/resistance.
   Specials: abduct kidnap mini giant baby yeet freeze spin invert blind levitate explode jail launch swap clone invisible
   slippery slow fast gravity ragdoll chicken pig noob naked thief drop burp scream honk vomit disco head drunk potato
   creeper raid zombie warden lightning lava flood meteor anvil earthquake swarm fire void tnt randommob mobparty
   web bounce jockey catrain ghost treasure love
 * /tiktok reset fixes size/gravity/effects if something gets stuck.
