# Minecraft Mafia — Moderator Guide (Complete Handbook)

Hardcore survival SMP Mafia plugin for **Paper 26.3** (**Java 25**).  
Every setting in `config.yml` can be viewed, edited, and saved in-game via `/mafia ...`.

For the player-facing rules book, see [HANDBOOK.md](HANDBOOK.md) (also distributed via `/handbook`).

---

## 1. Installation & Migration

1. Copy `build/libs/minecraft-mafia-1.0.0.jar` into `plugins/`.
2. *(Recommended)* Install **Simple Voice Chat** (open UDP port `24454`). Runs cleanly without it.
3. Start the server once to generate `plugins/MinecraftMafia/config.yml` (`config-version: 8`).
   - Existing older configs are **automatically backed up** to `config.yml.bak-v<old>-<timestamp>` before migrating (adds `roles.saboteur: 1`, `abilities.scatter-cooldown-seconds: 300`, `features.{drops,investigate,scatter}: true`, updates `border.*` & `auto-table` borders to the new formula while keeping unrelated edits).
4. Grant moderators `mafia.admin` (op by default).

> **Op Safety:** Alive participants lose op temporarily (saved to `suspended-ops.yml` for crash safety) and cannot run `/mafia`. Op is restored on death, `/mafia stop`, shutdown, or next startup. Spectators keep op; console can always moderate.

---

## 2. Starting Modes & 25-Row Auto Table

- **`/mafia start auto`** — Picks the exact row for `6–30` online listed players from `auto-table.<count>` for **that game only** (does not overwrite manual settings). Refuses `< 6` or `> 30`. Shows the chosen row before starting.
- **`/mafia settings auto <6-30>`** — Copies that row (including your edits to `auto-table`) + shared auto values into **manual settings** and saves `config.yml`, without starting a game. Tweak any value afterwards and run `/mafia start`. Refuses outside `6–30` or while a game is running.
- **`/mafia start`** — Uses manual settings (any player count >= 1 where roles fit).
- **`/mafia start test`** — Uses short `test-timers` (any player count >= 1).

### Shared Auto Values
- Saboteur: **`1` at every player count** (owns **Lights Out** exclusively)
- Killer cooldown: **`0` (No cooldown)**
- Innocent countdown: **`1` minute** (default for all modes)
- Lights Out: **`15s`** (Saboteur only, single use per game)
- Sneaky Murderer: **`20s` duration / `180s` cooldown**
- Tracker: **`10s` duration / `90s` cooldown**
- Scatter Charge: **`300s` personal / `30s` team cooldown**
- Final Hunt / Final Showdown: **`3m` / `60s`**
- Impostor damage multiplier: **`1.25x`**
- Border formula: `start = 300 + 25*(n-6)`, `end = 60 + 3*(n-6)`, `shrink = 15 + floor((n-6)/2)` min.

### Complete Auto Table (`auto-table.<6..30>`)

| Players | Impostors | Normal | Sab | Sneaky | Det | Doc | Sci | Track | Vig | Reveals | Shields | Border start | Border end | Shrink min | Grace min | Meet every min | Discuss s | Vote s |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 6 | 2 | 0 | 1 | 0 | 1 | 1 | 0 | 0 | 0 | 1 | 1 | 300 | 60 | 15 | 3 | 6 | 60 | 30 |
| 7 | 2 | 0 | 1 | 0 | 1 | 1 | 0 | 0 | 0 | 1 | 1 | 325 | 63 | 15 | 3 | 6 | 65 | 30 |
| 8 | 2 | 0 | 1 | 0 | 1 | 1 | 1 | 1 | 0 | 1 | 1 | 350 | 66 | 16 | 3 | 6 | 70 | 30 |
| 9 | 3 | 0 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 2 | 1 | 375 | 69 | 16 | 3 | 6 | 75 | 30 |
| 10 | 3 | 0 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 2 | 2 | 400 | 72 | 17 | 3 | 6 | 80 | 30 |
| 11 | 3 | 0 | 1 | 1 | 1 | 1 | 1 | 1 | 1 | 2 | 2 | 425 | 75 | 17 | 3 | 7 | 85 | 30 |
| 12 | 4 | 1 | 1 | 1 | 2 | 1 | 1 | 1 | 1 | 2 | 2 | 450 | 78 | 18 | 4 | 7 | 90 | 30 |
| 13 | 4 | 1 | 1 | 1 | 2 | 1 | 1 | 1 | 1 | 2 | 2 | 475 | 81 | 18 | 4 | 7 | 95 | 45 |
| 14 | 4 | 1 | 1 | 1 | 2 | 2 | 1 | 1 | 1 | 2 | 2 | 500 | 84 | 19 | 4 | 7 | 100 | 45 |
| 15 | 4 | 1 | 1 | 1 | 2 | 2 | 1 | 1 | 1 | 2 | 2 | 525 | 87 | 19 | 4 | 7 | 105 | 45 |
| 16 | 5 | 1 | 1 | 2 | 2 | 2 | 1 | 1 | 1 | 2 | 2 | 550 | 90 | 20 | 4 | 7 | 110 | 45 |
| 17 | 5 | 1 | 1 | 2 | 2 | 2 | 1 | 1 | 1 | 2 | 2 | 575 | 93 | 20 | 4 | 7 | 115 | 45 |
| 18 | 5 | 1 | 1 | 2 | 2 | 2 | 1 | 2 | 1 | 2 | 2 | 600 | 96 | 21 | 4 | 8 | 120 | 45 |
| 19 | 6 | 2 | 1 | 2 | 2 | 2 | 1 | 2 | 1 | 2 | 2 | 625 | 99 | 21 | 4 | 8 | 125 | 45 |
| 20 | 6 | 2 | 1 | 2 | 3 | 2 | 1 | 2 | 2 | 2 | 2 | 650 | 102 | 22 | 4 | 8 | 130 | 45 |
| 21 | 6 | 2 | 1 | 2 | 3 | 2 | 1 | 2 | 2 | 2 | 2 | 675 | 105 | 22 | 5 | 8 | 135 | 45 |
| 22 | 6 | 2 | 1 | 2 | 3 | 2 | 2 | 2 | 2 | 2 | 2 | 700 | 108 | 23 | 5 | 8 | 140 | 45 |
| 23 | 7 | 2 | 1 | 3 | 3 | 2 | 2 | 2 | 2 | 2 | 2 | 725 | 111 | 23 | 5 | 8 | 145 | 45 |
| 24 | 7 | 2 | 1 | 3 | 3 | 3 | 2 | 2 | 2 | 2 | 2 | 750 | 114 | 24 | 5 | 8 | 150 | 45 |
| 25 | 7 | 2 | 1 | 3 | 3 | 3 | 2 | 2 | 2 | 2 | 2 | 775 | 117 | 24 | 5 | 9 | 155 | 45 |
| 26 | 7 | 2 | 1 | 3 | 3 | 3 | 2 | 2 | 2 | 2 | 2 | 800 | 120 | 25 | 5 | 9 | 160 | 45 |
| 27 | 8 | 3 | 1 | 3 | 3 | 3 | 2 | 2 | 2 | 2 | 2 | 825 | 123 | 25 | 5 | 9 | 165 | 45 |
| 28 | 8 | 3 | 1 | 3 | 3 | 3 | 2 | 2 | 2 | 2 | 2 | 850 | 126 | 26 | 5 | 9 | 170 | 45 |
| 29 | 8 | 3 | 1 | 3 | 3 | 3 | 2 | 2 | 2 | 2 | 2 | 875 | 129 | 26 | 5 | 9 | 175 | 45 |
| 30 | 8 | 3 | 1 | 3 | 3 | 3 | 2 | 2 | 2 | 2 | 2 | 900 | 132 | 27 | 5 | 9 | 180 | 45 |

*(Every row has `boss = 1` and `saboteur = 1` included inside `Impostors`.)*

---

## 3. Experimental Role: Vigilante *(Now Active in Auto)*

> **Note:** Still omitted from the player-facing `/handbook` and `HANDBOOK.md`. In auto mode: `0` (6–8), `1` (9–19), `2` (20–30). Editable per row in `auto-table.<count>` and manually via `/mafia role vigilante <count>` (default `0`).

- Counts as **innocent**.
- Can kill `vigilante-kills` innocent player(s) (default `1`, `/mafia vigilantekills <n>`) without triggering the innocent countdown. Shield pops count as a kill.

---

## 4. Complete Moderator Commands (`/mafia ...`)

### Player List, Inspection & Elimination
| Command | Description |
|---|---|
| `/mafia add <player>` / `addall` | Add one player, or clear list first and add all online players. |
| `/mafia remove <player>` / `clearplayers` | Remove one player or clear the entire list. |
| `/mafia eliminate <player>` | Eliminate a living player (even if offline). |
| `/mafia revealroles` | **OP-only:** privately lists every participant's exact role and alive/dead status during an active game. |
| `/mafia list [test]` | Show all settings & players (`test` shows test timers). |

### Roles & Abilities
| Command | Description | Default |
|---|---|---|
| `/mafia role killer <n>` | Total impostors (includes boss, saboteur, and sneaky slots). | `5` |
| `/mafia role boss <0\|1>` | Mafia Boss slot inside total impostors. | `1` |
| `/mafia role saboteur <0\|1>` | Saboteur slot inside total impostors (owns Lights Out exclusively). | `1` |
| `/mafia role sneaky <n>` | Sneaky Murderer slots inside total impostors. | `1` |
| `/mafia role detective <n>` | Detective count. | `2` |
| `/mafia role doctor <n>` | Doctor count (uses `STICK` Protector item). | `1` |
| `/mafia role scientist <n>` | Scientist count. | `1` |
| `/mafia role tracker <n>` | Tracker count. | `1` |
| `/mafia role vigilante <n>` | Vigilante count. | `0` |
| `/mafia feature <drops\|investigate\|scatter> <on\|off>` | Toggle Supply Drops, Detective Investigation, or Scatter Charge. | `on / on / on` |
| `/mafia reveals <n>` | Max Detective Notebook reveals per game. | `2` |
| `/mafia shields <n>` | Independent shields per doctor. | `2` |
| `/mafia vigilantekills <n>` | Free innocent kills for Vigilante. | `1` |
| `/mafia scatter <s>` | Scatter Charge personal cooldown (team CD fixed at `30s`). | `300s` |
| `/mafia tracker <duration\|cooldown> <s>` | Tracker live duration / cooldown. | `10s / 90s` |
| `/mafia sneaky <duration\|cooldown> <s>` | Shadow Cloak invisibility duration / cooldown. | `20s / 180s` |
| `/mafia lightsout <s>` | Lights Out blindness duration for Saboteur (`0` disables). | `15s` |
| `/mafia killerdamage <1.0-2.0>` | Impostor damage multiplier (melee + own projectiles vs players). | `1.25` |

### Timers, Combat, Meetings & Toggles
| Command | Description | Default |
|---|---|---|
| `/mafia cooldown <min>` | Killer cooldown (`0` = No cooldown). | `0` |
| `/mafia countdown <min>` | Innocent-vs-innocent countdown. | `1` |
| `/mafia combattag <s>` | Combat-log tag duration (`0` disables). | `15` |
| `/mafia combatlog <on\|off>` | Kill players who disconnect while combat-tagged. | `on` |
| `/mafia grace <pvp\|all>` / `grace time <min>` | Grace damage mode / duration. | `all / 10m` |
| `/mafia meeting <min\|now>` | Meeting interval, or call a meeting immediately. | `60m` |
| `/mafia discussion <s>` / `votetime <s>` | Discussion / voting lengths (min `5s`). | `180s / 45s` |
| `/mafia finalhunt <min>` / `showdown <s>` | Post-border Final Hunt / Final Showdown durations. | `3m / 60s` |
| `/mafia votemode <public\|anonymous>` | Public results menu + 10s floating text vs counts only. | `public` |
| `/mafia votevoice <on\|off>` | Living voice chat during voting. | `on` |
| `/mafia meetingfreeze <on\|off>` | Confine living players to the meeting platform during meetings (Final Showdown always confines). | `on` |
| `/mafia meetingdc <on\|off>` | Kill players who disconnect during a meeting. | `off` |
| `/mafia shieldpop <teleport\|stay>` | Meeting countdown shield pop behavior. | `teleport` |
| `/mafia announce <on\|off>` | Public death/role announcements (always `killer`/`innocent`). | `off` |
| `/mafia chat <on\|off>` | Living text chat during discussion only. | `on` |
| `/mafia dimension <nether\|end> <on\|off>` | Toggle Nether/End portals (linked to game world dimensions). | `off / off` |
| `/mafia testtimer <grace\|cooldown\|countdown\|meeting\|discussion\|vote\|finalhunt\|showdown> <s>` | Edit test-mode timers. | `15/0/30/60/30/20/30/20` |

### World, Border, Spawn, Sounds & Presets
| Command | Description | Default |
|---|---|---|
| `/mafia settings auto <6-30>` | Load an auto-table row into manual settings without starting. | — |
| `/mafia border <start> <end> <min>` | Set border shrink (or `border <start\|end\|minutes> <val>`). | `450 78 18` |
| `/mafia circleradius <blocks>` | Meeting teleport circle radius. | `5.0` |
| `/mafia setspawn` / `clearspawn` | Set custom spawn or reset to world default. | World spawn |
| `/mafia sound <death\|shieldpop> <sound\|volume\|pitch\|test> [val]` | Configure or preview global sounds. | wither / totem |
| `/mafia newgen` | Generate a fresh random-seed world, build platform, move players, delete old generated world (never touches lobby). | — |
| `/mafia reload` | Reload `config.yml` from disk. | — |
| `/mafia start [auto\|test]` / `skip` / `stop` | Start, advance phase, or stop and restore state. | — |

---

## 5. Player & Spectator Commands

| Command | Access | Description |
|---|---|---|
| `/vote` | Living players during Vote | Open/reopen vote menu (changeable until time ends). |
| `/shield` | Living Doctor only | Shield GUI (also via right-clicking `STICK` item in slot 9). Dead players shown identically as decoys. |
| `/vitals` | Living Scientist only | Alive/dead screen (also via right-clicking `CLOCK` item in slot 9). |
| `/tpalive <player>` | Spectators & dead players | Teleport to an online living player. |
| `/handbook` | Outside games | Receive the Mafia Handbook written book. |

---

## 6. Hotbar Slots & Key Details

- **Slot 6 (index `5`):** Scatter Charge (`FIRE_CHARGE`, all impostors when enabled).
- **Slot 7 (index `6`):** Boss Compass (`COMPASS`, shows distance & right-click cycles targets) or Sneaky Shadow Cloak (`PHANTOM_MEMBRANE`).
- **Slot 8 (index `7`):** Private Role Handbook (`WRITTEN_BOOK`, stays readable during meetings).
- **Slot 9 (index `8`):** Detective Notebook (`WRITABLE_BOOK`), Doctor Protector (`STICK`), Scientist Vital Signs (`CLOCK`), Tracker (`RECOVERY_COMPASS`), or Lights Out (`ECHO_SHARD`, Saboteur only).
- All non-handbook role items are **always blocked during meetings** with clear messages, and open role menus close when a meeting begins.
- All protected items cannot be dropped, stored in containers, framed, placed on armor stands, or dropped on death. Detective Notebook cannot be signed.
- Detective reveals show exact role (`KILLER`, `MAFIA BOSS`, `Saboteur`, `SNEAKY MURDERER`, `Tracker`, etc.) while target is alive (hidden during Sneaky invisibility). Public death announcements still say only `killer`.
