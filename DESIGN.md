# Minecraft Mafia: Final Design (version 2)

Dec 22, 2026. This file is the source of truth and replaces every earlier version.

## Target
- One Paper plugin (.jar) for Paper 26.3, Java 25, Gradle with wrapper.
- Any number of players (recommended 25–30) plus any number of spectators.
- A normal vanilla survival world. No custom map.
- Voice chat uses Simple Voice Chat. The game must still run without it (moderators mute in Discord).

## The idea
A hardcore survival SMP in which some players are secret killers. Everyone plays normal survival: gathering, crafting, building and fighting. Anyone can attack and kill anyone. Death is permanent: the player spectates until the game ends.

## Roles
| Role | Default count | Ability |
|---|---|---|
| Killer | 5 | No penalty for killing. No special weapon. Kill cooldown of 10 minutes. Killers don't know each other. |
| Detective | 2 | Two reveals per game. Right-clicking a player with the book shows their exact role above their head, to this detective only, while that player is alive. Can write notes in the book. Book spawns in the main inventory (not hotbar) so it isn't accidentally shown. |
| Doctor | 1 | Two shields per doctor and a vital signs screen (via `/shield` and `/vitals`). |
| Innocent | Everyone else | No ability. |

Detective, doctor and innocent all count as innocents. Counts are set by command. Start is refused if special roles exceed the player count, or killers are half the players or more.

## Killing
- Fights use normal survival combat.
- An innocent who kills an innocent (or triggers a shield pop with a lethal blow) gets a private warning and a **5-minute** countdown on screen (adjustable via `/mafia countdown`), then dies.
- An innocent who kills a killer: nothing happens.
- A killer who kills anyone: no penalty and **no message** after a kill, whoever the victim is. A killer who kills a killer: only the victim dies.
- During a killer's cooldown or the grace period, no player-traceable attack (melee, projectiles, TNT, potion splashes, area effect clouds, evoker fangs, tameable pets) can deal **any** damage to another player (innocent or killer).
- Kills by direct hits and projectiles count. Deaths from mobs, falls, lava and so on are permanent too.
- **Anti-combat-logging:** During survival, players who deal or receive player-traceable damage are tagged in combat for 15 seconds (configurable via `/mafia combattag <seconds>`). Logging out while tagged kills the player automatically (items drop, head spawns, global death sound plays). Logging out while not in combat is safe.

## Doctor
- The doctor opens a GUI (`/shield`) to put a shield on a player. With both shields in use, the GUI asks which one to move. Esc cancels.
- Each doctor has 2 independent shields.
- Protected players are **not** notified when a shield is placed, moved, or lost because the doctor died. Nobody else can see the shield. They only find out when the shield actually saves them from dying. Killers can be protected.
- When a protected player would die, they are teleported to a safe spot inside the border with a totem pop (configurable during meetings via `/mafia shieldpop <teleport|stay>`), and that shield is gone for good. This includes death by countdown.
- One shield per player. The doctor cannot shield themselves.
- If the doctor dies, their shields disappear.
- Vital signs (`/vitals`): a screen showing which players are alive and which are dead, like Among Us. No roles, places or causes.

## Meetings & Timers
- An on-screen BossBar timer displays remaining time for every phase: grace period end, time until next meeting, discussion end, and voting end.
- Every 60 minutes, living players are teleported to the circle at spawn.
- Discussion (3 min), then an anonymous vote (45 s). Votes can be changed until time ends. Only final counts are shown.
- The top choice dies and spectates. A tie, or skip coming first, means nobody dies. Not voting counts as skip.
- No damage or hunger loss during meetings. A shield does not block a vote-out.
- Countdown deaths keep ticking during meetings (for online players).
- Afterwards, survivors return to where they were.

## Start and border
- Moderator adds players, sets roles and starts. Everyone else spectates.
- Players start at spawn with empty inventories and see their role privately. (Detectives receive their notebook in their main inventory, slots 9–35.)
- 10-minute grace period with no player damage (`pvp` only by default; `/mafia grace <pvp|all>` to block all damage).
- World border starts 1000 blocks wide and shrinks to 100 over 3 hours.
- The plugin does not reset the world. Moderators create a fresh world for each game.

## Deaths, disconnect, and winning
- A dead player leaves a head with their name. Items drop as normal.
- **Death announcements are off by default** for every cause (natural, murder, countdown, vote-out, combat-log, disconnect). Neither `killer` nor `innocent` is revealed publicly anywhere during the game. Moderators can enable announcements with `/mafia announce <on|off>`.
- Every death plays the wither spawn sound to all players at the same volume. A shield pop plays the totem sound to all players.
- Town wins when every killer is dead. Surviving killers win when they equal or outnumber everyone else. Nobody alive: draw.
- **Disconnect rules:**
  - Logging out while **in combat** during survival kills the player immediately.
  - Logging out while **not in combat** is safe: the player keeps their role and state on rejoin, and any active countdown pauses while offline.
  - Any player still disconnected when **discussion starts, voting starts, or voting ends** dies automatically (preventing glitches and stuck rounds).

## Chat, voice and hidden information
- Living players: proximity voice outside meetings; table-wide voice during discussion; muted during the vote.
- **Text chat is allowed for living players during discussion only by default** (off during grace, survival, and voting). Moderators can toggle it with `/mafia chat <on|off>` (default `on`).
- Spectators can talk among themselves and can hear and read the living. The living never hear or read spectators.
- Nametags hidden and tab list emptied at all times during a game (including meetings). Locator bar, death messages and advancement messages off.
- `/msg`, `/me`, `/teammsg` and similar blocked for players.

## Commands (moderators only)
| Command | Effect |
|---|---|
| `/mafia add`, `remove`, `list` | Manage the player list and view settings |
| `/mafia role <killer/detective/doctor> <count>` | Set role counts |
| `/mafia cooldown <minutes>` | Killer cooldown (default `10`) |
| `/mafia countdown <minutes>` | Innocent-vs-innocent countdown (default `5`) |
| `/mafia combattag <seconds>` | Anti-combat-log tag duration (default `15`; `0` disables) |
| `/mafia grace <pvp/all>` | Grace period damage blocking (default `pvp`) |
| `/mafia shieldpop <teleport/stay>` | Meeting countdown shield pop behavior (default `teleport`) |
| `/mafia announce <on/off>` | Death/role announcements (default `off`) |
| `/mafia chat <on/off>` | Living text chat during discussion only (default `on`) |
| `/mafia meeting <minutes>` | Time between meetings (default `60`) |
| `/mafia meeting now` | Call a meeting immediately |
| `/mafia border <start> <end> <minutes>` | Border settings (default `1000 100 180`) |
| `/mafia setspawn` | Set the spawn and meeting circle |
| `/mafia start`, `start test` | Start a game with any player count (`test`: short timers) |
| `/mafia skip`, `stop` | End the current phase, or end the game |

All timers, counts, border, announcement, chat, combat tag, and sound settings are saved in `config.yml`.

## Delivery
Plugin .jar, default `config.yml`, `MODERATOR_GUIDE.md`, and `README.md`. The server host must open a port for voice chat.
