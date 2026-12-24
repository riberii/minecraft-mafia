# Minecraft Mafia: Final Design (version 5)

Dec 24, 2026. Reflects the latest implemented design (`config-version: 7`).

## Target
- Paper 26.3, Java 25, Gradle with wrapper.
- Manual/test: any player count >= 1. Auto mode: 6–30 players (`auto-table.<6..30>`). Unlimited spectators.
- Simple Voice Chat soft dependency. Runs cleanly without it.

## Impostor Team (all count as killers)
Total impostors set via `/mafia role killer <n>`. Subtypes sit inside that total (`boss + sneaky <= total`; with 1 impostor, he is the boss).
- **Killer:** normal impostor, no extra ability.
- **Mafia Boss** (default `1` whenever total >= 1, `/mafia role boss <0|1>`): gets a protected **Boss Compass** (slot index 6) using lodestone target (`isLodestoneTracked = false`) pointing to another living online impostor in the same world.
  - While held in **either hand**, shows distance in whole blocks (`"Impostor: <N> blocks"`) on the action bar (updated every 5 ticks; never shows name/role).
  - Right-click cycles targets: nearest -> 2nd nearest -> 3rd nearest -> ... -> back to nearest (`"Target X of Y"`). Locks onto target until next click or target dies/leaves/changes world. Single-fire guard prevents double-firing from both hands.
  - Spins as `"Broken Compass"` when alone; shows `"N/A"` and spins during meetings.
- **Sneaky Murderer** (manual default `1`, `/mafia role sneaky <n>`): gets a protected **Shadow Cloak** (slot index 6). Right-click during combat phases (`SURVIVAL`, `FINAL_HUNT`, `FINAL_SHOWDOWN`, not combat-tagged) to become fully invisible to all living players (`hidePlayer`, hiding armor/items/particles + detective role labels) for `20s` (CD `180s`, `/mafia sneaky <duration|cooldown> <seconds>`). Ends immediately on combat, meeting start, death, disconnect, stop, or shutdown.
- **Shared Impostor Features:**
  - **No kill cooldown by default** (`0` in manual, test, and auto). Adjustable via `/mafia cooldown <minutes>`. Shows `"No cooldown"` when 0.
  - **Lights Out** (slot index 8): single team use per game. Blinds every living non-impostor for `15s` (`/mafia lightsout <seconds>`, `0` disables). Milk-proof. Removed from all impostors (including offline on rejoin) once used; only living impostors notified. Cleared on meeting/stop/shutdown.
  - **Damage multiplier:** `1.25x` default (`/mafia killerdamage <1.0-2.0>`) on melee and own projectiles vs players only, applied before lethal/shield checks.

## Innocent Team
- **Detective** (manual default `2`): `WRITABLE_BOOK` (slot index 8). Shows exact role (`KILLER`, `MAFIA BOSS`, `SNEAKY MURDERER`, `Tracker`, etc.) privately above living targets. Always blocked during meetings (`"N/A"`, consumes nothing).
- **Doctor** (manual default `1`): **`BARRIER` Protector item** (slot index 8) + `/shield` only (no vitals). Lists every participant (alive or dead) identically; shielding a dead player uses a silent decoy slot and shows the same message. Blocked during meetings.
- **Scientist** (manual default `1`): `CLOCK` Vital Signs item (slot index 8) + `/vitals`. Alive/dead only. Blocked during meetings.
- **Tracker** (manual default `1`, auto `0`/`1`/`2`): `RECOVERY_COMPASS` (slot index 8). Innocent team. Right-click opens head GUI (up to 54 slots) of all other living players (no roles). Shows live `X, Y, Z`, dimension, distance, and tracker's own coords on action bar every `10` ticks (0.5s) for `10s` (default `/mafia tracker duration <s>`). Warns target (`"Someone is tracking you!"` + sound). Sends last position once in chat when duration ends. `90s` cooldown starting on activation (`/mafia tracker cooldown <s>`). Blocked during grace & meetings (`"N/A"`). Invisible Sneaky target shows `"Signal lost"` (no cooldown on click, no post-vanish chat message if vanished mid-track).
- **Vigilante *(experimental)*** (manual default `0`, auto `0` for 6–8 / `1` for 9–19 / `2` for 20–30): counts as innocent; configurable free innocent kills (`/mafia vigilantekills <n>`, default `1`). Shield pop counts as a kill.
- **Innocent:** no special ability. Innocent-vs-innocent countdown defaults to `1 minute` across all modes.

## Hotbar Layout & Item Protection
- **Slot 7 (index 6):** Boss Compass (`COMPASS`) or Shadow Cloak (`PHANTOM_MEMBRANE`).
- **Slot 8 (index 7):** Private Role Handbook (`WRITTEN_BOOK`) — remains readable during meetings.
- **Slot 9 (index 8):** Detective Notebook (`WRITABLE_BOOK`), Doctor Protector (`BARRIER`), Scientist Vital Signs (`CLOCK`), Tracker (`RECOVERY_COMPASS`), or Lights Out (`ECHO_SHARD`).
- All protected against dropping, containers, item frames, armor stands, and signing (notebook). Vanish on death and never drop.
- **All role items except the plain Role Handbook are always blocked during meetings (`"N/A"`, consume nothing).** Open role GUIs close automatically when a meeting starts.

## Meetings, Voting & Platform
- Flat, protected circular platform at spawn (diameter 23, fits 30 players).
- Living players confined to the platform during meetings when `/mafia meetingfreeze` is ON (blocks walking/jumping out, building out, elytra, vehicles, ender pearls, chorus fruit, wind charges). Plugin teleports still work. Spectators unrestricted.
- Voting is `public` by default (`/mafia votemode <public|anonymous>`): results menu + floating text (`→ Name` / `→ Skip`) for 10s. Voted-out player teleported to center with non-damaging lightning effect.
- Living voice ON during both discussion and voting by default (`/mafia votevoice <on|off>`).

## Post-Border Endgame (`FINAL_HUNT` -> `FINAL_SHOWDOWN`)
- **Phase A — `FINAL_HUNT`** (default `3m` via `/mafia finalhunt <minutes>`, test `30s`): starts automatically when the border reaches its final size (deferred until after an active meeting ends). Normal play, combat & role items work, no more meetings scheduled. Title, sound, BossBar, chat rules, per-team goals, last-10s tick sounds.
- **Phase B — `FINAL_SHOWDOWN`** (default `60s` via `/mafia showdown <seconds>`, test `20s`): teleports all living online players from any dimension to unique spaced spots on the meeting platform. Confined **regardless of `meetingfreeze`**. NOT a meeting: no vote, PvP ON, role items work. **3s no-damage grace**, then showdown timer starts. Reaching `0` with no prior win -> **Innocents WIN (`TOWN_WIN`)**.

## Auto Table & Manual Loading
- 25 individual entries under `auto-table.<6..30>` in `config.yml` (`config-version: 7`, removes deprecated `meeting-reveal`, adds `tracker` & `vigilante` keys while preserving user edits, backs up old config on migration).
- `/mafia start auto` applies the matching row for that game only without overwriting manual settings.
- `/mafia settings auto <6-30>` copies that row into manual settings and saves `config.yml` without starting a game.
- OP-only `/mafia revealroles` lists every participant's role and alive/dead status privately during an active game.
