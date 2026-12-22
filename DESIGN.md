# Minecraft Mafia: Final Design (version 2)

Dec 22, 2026. This file is the source of truth and replaces every earlier version.

## Target
- One Paper plugin (.jar) for Paper 26.3, Java 25, Gradle with wrapper.
- 25–30 players plus any number of spectators.
- A normal vanilla survival world. No custom map.
- Voice chat uses Simple Voice Chat. The game must still run without it (moderators mute in Discord).

## The idea
A hardcore survival SMP in which some players are secret killers. Everyone plays normal survival: gathering, crafting, building and fighting. Anyone can attack and kill anyone. Death is permanent: the player spectates until the game ends.

## Roles
| Role | Default count | Ability |
|---|---|---|
| Killer | 5 | No penalty for killing. No special weapon. Kill cooldown of 10 minutes. Killers don't know each other. |
| Detective | 2 | Two reveals per game. Right-clicking a player with the book shows their exact role above their head, to this detective only, while that player is alive. Can write notes in the book. |
| Doctor | 1 | Two shields and a vital signs screen. |
| Innocent | Everyone else | No ability. |

Detective, doctor and innocent all count as innocents. Counts are set by command. Start is refused if special roles exceed the player count, or killers are half the players or more.

## Killing
- Fights use normal survival combat.
- An innocent who kills an innocent gets a private warning and a 5-minute countdown on screen, then dies.
- An innocent who kills a killer: nothing happens.
- A killer who kills anyone: no penalty. If the victim was innocent, the killer gets a private reminder. A killer who kills a killer: only the victim dies.
- During a killer's cooldown, their attacks cannot deliver the finishing blow to a player.
- Kills by direct hits and projectiles count. Deaths from mobs, falls, lava and so on are permanent too.

## Doctor
- The doctor opens a GUI to put a shield on a player. With both shields in use, the GUI asks which one to move. Esc cancels.
- The protected player is told. Nobody else can see the shield. Killers can be protected.
- When a protected player would die, they are teleported to a safe spot inside the border with a totem pop, and that shield is gone for good. This includes death by countdown.
- One shield per player. The doctor cannot shield themselves.
- If the doctor dies, their shields disappear.
- Vital signs: a screen showing which players are alive and which are dead, like Among Us. No roles, places or causes.

## Meetings
- Every 60 minutes, living players are teleported to the circle at spawn.
- Discussion (3 min), then an anonymous vote (45 s). Votes can be changed until time ends. Only final counts are shown.
- The top choice dies and spectates. A tie, or skip coming first, means nobody dies. Not voting counts as skip.
- No damage or hunger loss during meetings. A shield does not block a vote-out.
- Countdown deaths keep ticking during meetings.
- Afterwards, survivors return to where they were.

## Start and border
- Moderator adds players, sets roles and starts. Everyone else spectates.
- Players start at spawn with empty inventories and see their role privately.
- 10-minute grace period with no player damage.
- World border starts 1000 blocks wide and shrinks to 100 over 3 hours.
- The plugin does not reset the world. Moderators create a fresh world for each game.

## Deaths and winning
- A dead player leaves a head with their name. Items drop as normal.
- At each meeting, players who died since the last one are announced as "killer" or "innocent".
- Every death plays the wither spawn sound to all players at the same volume. A shield pop plays the totem sound to all players.
- Town wins when every killer is dead. Surviving killers win when they equal or outnumber everyone else. Nobody alive: draw.
- A player disconnected when a meeting ends counts as dead.

## Chat, voice and hidden information
- Living players: proximity voice and no text chat outside meetings; table-wide voice and text chat during discussion; muted during the vote.
- Spectators can talk among themselves and can hear and read the living. The living never hear or read spectators.
- Nametags hidden. Tab list emptied. Locator bar, death messages and advancement messages off.
- /msg, /me, /teammsg and similar blocked for players.

## Commands (moderators only)
| Command | Effect |
|---|---|
| /mafia add, remove, list | Manage the player list |
| /mafia role <killer/detective/doctor> <count> | Set role counts |
| /mafia cooldown <minutes> | Killer cooldown |
| /mafia meeting <minutes> | Time between meetings |
| /mafia meeting now | Call a meeting immediately |
| /mafia border <start> <end> <minutes> | Border settings |
| /mafia setspawn | Set the spawn and meeting circle |
| /mafia start, start test | Start a game (test: 3 or more players, short timers) |
| /mafia skip, stop | End the current phase, or end the game |

All timers, counts, border and sound settings are saved in config.yml.

## Delivery
Plugin .jar, default config.yml and a short moderator guide. The server host must open a port for voice chat.
