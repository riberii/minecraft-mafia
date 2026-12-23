# Minecraft Mafia — Moderator Guide (Complete Handbook)

This plugin runs a hardcore survival SMP Mafia game on **Paper 26.3** (**Java 25**).  
Every single setting in `config.yml` can be viewed, adjusted, and saved in-game via `/mafia ...` commands.

For the player-facing rules book, see [HANDBOOK.md](HANDBOOK.md) (also distributed in-game via `/handbook`).

---

## 1. Installation

1. Copy `build/libs/minecraft-mafia-1.0.0.jar` into your server's `plugins/` folder.
2. *(Recommended)* Install **Simple Voice Chat** on the server and have players install the matching client mod (open UDP port `24454`). The plugin also runs cleanly without it.
3. Start the server once to generate `plugins/MinecraftMafia/config.yml` (`config-version: 5`). Older configs auto-migrate (`grace-block-mode` → `all`, new roles/flags, and long-game `auto-tiers` updated).
4. Grant moderators `mafia.admin` (op by default).

> **Note on Op Safety:** While a game is active, alive participants automatically have their op suspended (saved to `suspended-ops.yml` so crashes cannot lose it) and are blocked from running `/mafia` even if they have the permission node. Op is restored on death, `/mafia stop`, server shutdown, or next startup after a crash. Spectators keep op and console can always moderate.

---

## 2. Starting a Game

- **`/mafia start auto`** — Picks balanced roles, abilities, border, and timers from the online listed player count (`6–8`, `9–12`, `13–17`, `18–23`, `24–30`) **for that game only** without overwriting manual settings. Displays chosen settings to the moderator. Refuses `< 6` or `> 30` players. Vigilante is always `0` in auto; combat tag stays as configured.
- **`/mafia start`** — Uses your manual settings (any player count >= 1).
- **`/mafia start test`** — Uses short `test-timers` (any player count >= 1).

### Long-Game Auto Mode Table (editable under `auto-tiers` in `config.yml`)

| Setting | 6–8 | 9–12 | 13–17 | 18–23 | 24–30 |
|---|---|---|---|---|---|
| Killers | 1 | 2 | 3 | 4 | 5 |
| Detectives | 1 | 1 | 1 | 2 | 2 |
| Doctors | 1 | 1 | 1 | 1 | 2 |
| Scientists | 1 | 1 | 1 | 1 | 1 |
| Reveals per detective | 1 | 2 | 2 | 2 | 2 |
| Shields per doctor | 2 | 2 | 2 | 2 | 2 |
| Border start → end | 350 → 80 | 450 → 90 | 550 → 100 | 700 → 110 | 800 → 130 |
| Border shrink (min) | 80 | 90 | 100 | 100 | 110 |
| Grace (min) | 10 | 10 | 10 | 10 | 10 |
| Killer cooldown (min) | 7 | 9 | 10 | 11 | 11 |
| Innocent countdown (min) | 5 | 5 | 5 | 5 | 5 |
| Time between meetings (min) | 18 | 18 | 17 | 15 | 14 |
| Discussion (sec) | 150 | 180 | 210 | 210 | 240 |
| Vote (sec) | 45 | 45 | 60 | 60 | 60 |

---

## 3. Experimental Role: Vigilante *(Manual Only)*

> **Experimental:** Vigilante is **not** included in `/mafia start auto`, the in-game handbook, or `HANDBOOK.md`. Set it manually with `/mafia role vigilante <count>` (default `0`).

- Counts as **innocent** for win checks and death announcements.
- Can kill `vigilante-kills` innocent player(s) (default `1`, adjustable via `/mafia vigilantekills <n>`) **without** triggering the innocent countdown.
- A doctor shield pop triggered by a lethal hit from a Vigilante **counts as a kill** and consumes 1 free charge.
- Once free kills are exhausted, killing or shield-popping an innocent starts the normal countdown. Killing a killer never consumes a charge.

---

## 4. Complete Moderator Command Reference (`/mafia ...`)

### Player List & Elimination
| Command | Description |
|---|---|
| `/mafia add <player>` | Adds a player (online or previously joined) to the list. |
| `/mafia addall` | Clears the list first, then adds every online player. |
| `/mafia remove <player>` | Removes a player from the list. |
| `/mafia clearplayers` | Clears the entire player list. |
| `/mafia eliminate <player>` | Eliminates a living player (even if offline/never rejoined). |
| `/mafia list [test]` | Shows all settings and players (`test` shows test-mode timers). |

### Roles & Abilities
| Command | Description | Default |
|---|---|---|
| `/mafia role <killer\|detective\|doctor\|scientist\|vigilante> <count>` | Sets role count. | `5 / 2 / 1 / 1 / 0` |
| `/mafia reveals <count>` | Detective Notebook reveals per game. | `2` |
| `/mafia shields <count>` | Independent shields per doctor. | `2` |
| `/mafia vigilantekills <count>` | Free innocent kills for Vigilante *(experimental)*. | `1` |

### Timers, Combat & Disconnects
| Command | Description | Default |
|---|---|---|
| `/mafia grace <pvp\|all>` | Grace blocks player-traceable damage or **all** damage. | `all` |
| `/mafia grace time <minutes>` | Grace duration (`0` disables). | `10` |
| `/mafia cooldown <minutes>` | Killer cooldown (`0` disables). | `10` |
| `/mafia countdown <minutes>` | Innocent-vs-innocent countdown (`0` disables). | `5` |
| `/mafia combattag <seconds>` | Combat-log tag duration (`0` disables). | `15` |
| `/mafia combatlog <on\|off>` | Logging out while combat-tagged kills automatically. | `on` |
| `/mafia meetingdc <on\|off>` | Disconnecting during a meeting kills automatically. | `off` |
| `/mafia meeting <minutes\|now>` | Meeting interval, or call a meeting immediately. | `60` |
| `/mafia discussion <seconds>` | Discussion duration (min `5`). | `180` |
| `/mafia votetime <seconds>` | Voting duration (min `5`). | `45` |
| `/mafia testtimer <grace\|cooldown\|countdown\|meeting\|discussion\|vote> <sec>` | Edit test-mode timers. | `15/30/30/60/30/20` |

### Meetings, Chat, Voice & Toggles
| Command | Description | Default |
|---|---|---|
| `/mafia votemode <public\|anonymous>` | `public`: results menu + floating vote text for 10 s. `anonymous`: counts only. | `public` |
| `/mafia votevoice <on\|off>` | Living voice chat stays ON during voting too. | `on` |
| `/mafia chat <on\|off>` | Living text chat during discussion only. | `on` |
| `/mafia announce <on\|off>` | Public death/role announcements for all causes. | `off` |
| `/mafia shieldpop <teleport\|stay>` | Meeting countdown shield pop behavior. | `teleport` |
| `/mafia dimension <nether\|end> <on\|off>` | Toggle Nether/End portals (linked to the current game world's dimensions when enabled). | `off / off` |

### World, Border, Spawn & Sounds
| Command | Description | Default |
|---|---|---|
| `/mafia newgen` | Warns players, creates a new random-seed overworld, builds the meeting platform, moves everyone with cleared inventories & handbook, deletes previous plugin-generated worlds (never touches the default lobby world). Refused during a game. | — |
| `/mafia border <start> <end> <minutes>` | Sets border shrink (or `/mafia border <start\|end\|minutes> <value>`). | `1000 100 180` |
| `/mafia circleradius <blocks>` | Meeting teleport circle radius (min `1.0`). | `5.0` |
| `/mafia setspawn` / `clearspawn` | Save spawn & meeting center, or revert to world default. | World spawn |
| `/mafia sound <death\|shieldpop> <sound\|volume\|pitch\|test> [val]` | Configure or preview global sounds. | wither / totem |
| `/mafia reload` | Reload `config.yml` from disk. | — |
| `/mafia start [auto\|test]` / `skip` / `stop` | Start, advance phase, or stop and restore state. | — |

---

## 5. Player & Spectator Commands

| Command | Who can use it | Description |
|---|---|---|
| `/vote` | Living players during Vote | Opens/reopens vote menu (changeable until time ends; fits 30+ players). |
| `/shield` | Living **Doctor** only | Assigns/moves shields (also via right-clicking the Shield item in slot 9). Menu lists **every** participant (alive or dead) identically; shielding a dead player shows the same message and does nothing. |
| `/vitals` | Living **Scientist** only | Alive/dead vital signs screen (also via right-clicking the Clock item in slot 9). |
| `/tpalive <player>` | Spectators & dead players only | Teleports to an online living player (tab-completed). |
| `/handbook` | Players while no game is running | Gives the Mafia Handbook written book again. |

---

## 6. Key Gameplay Details

- **Role handbook (slot 8 / index 7) & start settings broadcast:** Every player receives a private, role-specific handbook written book in hotbar slot 8 containing their exact role guide (including a killer's exact cooldown) and all settings for the current game. A settings summary is also broadcast in chat at game start (no roles leaked). Like role items, role handbooks cannot be dropped, stored, framed, or dropped on death.
- **Role items (slot 9 / index 8):** Detective Notebook (`WRITABLE_BOOK`), Doctor Shield (`SHIELD`), and Scientist Vital Signs (`CLOCK`). Cannot be dropped (returns to an empty slot; if full, swaps into a non-hotbar slot and drops that item), cannot be put into containers, item frames, or armor stands, and the Detective Notebook cannot be signed. All role items vanish on death and never drop.
- **Meeting platform & safe teleports:** A flat, protected circular platform fitting 30 players is built at spawn (protected from breaking, placing, explosions, fire, and liquids). Every plugin teleport uses safe ground + 2 blocks headroom + unique spot checking.
- **Meeting corpses:** Floating name labels above all corpses are removed when a meeting is called; head blocks stay.
- **Vote execution:** In public mode, a results menu opens and floating text (`→ Name` / `→ Skip`) displays above each voter for 10 seconds. The voted-out player is then teleported to the center of the circle and struck with a non-damaging lightning effect.
- **Disconnects:** With `meetingdc off` (default), disconnecting during a meeting does not kill; rejoining moves the player to the circle if a meeting is active, or their pre-meeting spot if it ended. Combat logging still kills by default (`combatlog on`).
