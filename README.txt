v1.1.0 - upload the "src" folder + gradle.properties to GitHub (overwrite), wait for the green build, replace the jar,
delete %appdata%\.minecraft\config\tiktoklive, fully restart Minecraft.

COMMANDS (all start with /tiktok)
 connect <name> | disconnect | key <euler key> | status | pause | resume | reload
 mobs <true/false> | blocks <true/false> | hostile <true/false>
 blacklist mob add|remove <name>      blacklist block add|remove <name>      blacklist list
 ban <tiktok handle> | unban <handle>
 set cooldown|permessage|maxalive|ratelimit|layers <number>
 undo   (restores the last chunk change, up to 5)      clear   (removes all chat-spawned mobs)
Chat tricks: "zombie x3", "3 zombie", "creepers" (max set by permessage).
Config file: config/tiktoklive/config.json
