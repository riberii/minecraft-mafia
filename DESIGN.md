# Minecraft Mafia: Final Design (version 6)

Dec 24, 2026. Reflects the latest implemented design (`config-version: 8`).

## Target
- Paper 26.3, Java 25, Gradle with wrapper.
- Manual/test: any player count >= 1. Auto mode: 6–30 players (`auto-table.<6..30>`). Unlimited spectators.
- Simple Voice Chat soft dependency. Runs cleanly without it.

## Impostor Team (all count as killers)
Total impostors set via `/mafia role killer <n>`. Subtypes sit inside that total in assignment order: **Boss -> Saboteur -> Sneaky -> Normal** (`boss + saboteur + sneaky <= total`).
- **Killer:** normal impostor, no extra ability.
- **Mafia Boss** (default `1` whenever total >= 1, `/mafia role boss <0|1>`): gets a protected **Boss Compass** (slot index 6) using lodestone target (`isLodestoneTracked = false`) pointing to another living online impostor in the same world.
  - While held in **either hand**, shows distance in whole blocks (`"Impostor: <N> blocks"`) on the action bar (updated every 5 ticks; never shows name/role).
  - Right-click cycles targets: nearest -> 2nd nearest -> 3rd nearest -> ... -> back to nearest (`"Target X of Y"`). Locks onto target until next click or target dies/leaves/changes world. Single-fire guard prevents double-firing from both hands.
  - Spins as `"Broken Compass"` when alone; shows `"Boss Compass (Offline)"` and spins during meetings.
- **Saboteur** (default `1` in manual & every auto row, max `1`, `/mafia role saboteur <0|1>`): owns **Lights Out** exclusively (slot index 8). Single use per game; blinds every living non-impostor for `15s` (`/mafia lightsout <seconds>`, `0` disables). Milk-proof. Detective reveal shows `"Saboteur"`.
- **Sneaky Murderer** (manual default `1`, `/mafia role sneaky <n>`): gets a protected **Shadow Cloak** (slot index 6). Right-click during combat phases (`SURVIVAL`, `FINAL_HUNT`, `FINAL_SHOWDOWN`, not combat-tagged) to become fully invisible to all living players (`hidePlayer`, hiding armor/items/particles + detective role labels) for `20s` (CD `180s`, `/mafia sneaky <duration|cooldown> <seconds>`). Ends immediately on combat, meeting start, death, disconnect, stop, or shutdown.
- **Shared Impostor Features:**
  - **Scatter Charge** (slot index 5, `FIRE_CHARGE`, toggle `/mafia feature scatter <on|off>`): throws a projectile that launches living non-impostors within `8 blocks` outward with `4s` Slowness. No damage, no block break, no fall damage from launch, no combat tag, doesn't affect impostors, clamped inside border and Final Showdown platform. Personal CD `300s` (`/mafia scatter <seconds>`), team CD `30s`.
  - **No kill cooldown by default** (`0` in manual, test, and auto). Adjustable via `/mafia cooldown <minutes>`. Shows `"No cooldown"` when 0.
  - **Damage multiplier:** `1.25x` default (`/mafia killerdamage <1.0-2.0>`) on melee and own projectiles vs players only, applied before lethal/shield checks.

## Innocent Team
- **Detective** (manual default `2`): `WRITABLE_BOOK` (slot index 8). Shows exact role (`KILLER`, `MAFIA BOSS`, `Saboteur`, `SNEAKY MURDERER`, `Tracker`, etc.) privately above living targets. When **Investigation** (`/mafia feature investigate <on|off>`, default `on`) is enabled, starts with `1` reveal, earns `+1` every `6m` up to configured max, and requires staying within `10 blocks` with line of sight for `10s`. Always blocked during meetings with a clear message.
- **Doctor** (manual default `1`): **`STICK` Protector item** (slot index 8) + `/shield` only (no vitals). Lists every participant (alive or dead) identically; shielding a dead player uses a silent decoy slot and shows the same message. Blocked during meetings.
- **Scientist** (manual default `1`): `CLOCK` Vital Signs item (slot index 8) + `/vitals`. Alive/dead only. Blocked during meetings.
- **Tracker** (manual default `1`, auto `0`/`1`/`2`): `RECOVERY_COMPASS` (slot index 8). Innocent team. Right-click opens head GUI (up to 54 slots) of all other living players (no roles). Shows live `X, Y, Z`, dimension, distance, and tracker's own coords on action bar every `10` ticks (0.5s) for `10s` (default `/mafia tracker duration <s>`). Warns target (`"Someone is tracking you!"` + sound). Sends last position once in chat when duration ends. `90s` cooldown starting on activation (`/mafia tracker cooldown <s>`). Blocked during grace & meetings (`"N/A"`). Invisible Sneaky target shows `"Signal lost"` (no cooldown on click, no post-vanish chat message if vanished mid-track).
- **Vigilante *(experimental)*** (manual default `0`, auto `0` for 6–8 / `1` for 9–19 / `2` for 20–30): counts as innocent; configurable free innocent kills (`/mafia vigilantekills <n>`, default `1`). Shield pop counts as a kill.
- **Innocent:** no special ability. Innocent-vs-innocent countdown defaults to `1 minute` across all modes.

## Hotbar Layout & Item Protection
- **Slot 6 (index 5):** Scatter Charge (`FIRE_CHARGE`, all impostors).
- **Slot 7 (index 6):** Boss Compass (`COMPASS`) or Shadow Cloak (`PHANTOM_MEMBRANE`).
- **Slot 8 (index 7):** Private Role Handbook (`WRITTEN_BOOK`) — remains readable during meetings.
- **Slot 9 (index 8):** Detective Notebook (`WRITABLE_BOOK`), Doctor Protector (`STICK`), Scientist Vital Signs (`CLOCK`), Tracker (`RECOVERY_COMPASS`), or Lights Out (`ECHO_SHARD`, Saboteur only).
- All protected against dropping, containers, item frames, armor stands, and signing (notebook). Vanish on death and never drop.
- **All role items except the plain Role Handbook are always blocked during meetings with clear messages explaining why and when they work again.** Open role GUIs close automatically when a meeting starts.

## Supply Drops, Hunger & Border Formula
- **Supply Drops** (`/mafia feature drops <on|off>`, default `on`): every `4m` after grace, spawns `max(2, living/6)` gold-block markers far apart inside the current border. Stand on one for `5s` (max `1` other living player within `10` blocks) to claim `8` cooked beef + random golden apple, shield, or bow + `16` arrows. Expires after `2m`.
- **Vanilla Hunger:** starting saturation fixed to `5.0f` (vanilla default instead of `20.0f`); Peaceful worlds are temporarily upgraded to `NORMAL` during a game and restored afterward. Hunger is frozen only during meetings.
- **Border Formula (`auto-table.<n>`):** `start = 300 + 25*(n-6)`, `end = 60 + 3*(n-6)`, `shrink = 15 + floor((n-6)/2)` minutes. Manual default matches `n = 12` (`450 -> 78` in `18m`).

## Meetings, Voting & Platform
- Flat, protected circular platform at spawn (diameter 23, fits 30 players).
- Living players confined to the platform during meetings when `/mafia meetingfreeze` is ON (blocks walking/jumping out, building out, elytra, vehicles, ender pearls, chorus fruit, wind charges). Plugin teleports still work. Spectators unrestricted.
- Voting is `public` by default (`/mafia votemode <public|anonymous>`): results menu + floating text (`→ Name` / `→ Skip`) for 10s. Voted-out player teleported to center with non-damaging lightning effect.
- Living voice ON during both discussion and voting by default (`/mafia votevoice <on|off>`).

## Post-Border Endgame (`FINAL_HUNT` -> `FINAL_SHOWDOWN`)
- **Phase A — `FINAL_HUNT`** (default `3m` via `/mafia finalhunt <minutes>`, test `30s`): starts automatically when the border reaches its final size (deferred until after an active meeting ends). Normal play, combat & role items work, no more meetings scheduled. Title, sound, BossBar, chat rules, per-team goals, last-10s tick sounds.
- **Phase B — `FINAL_SHOWDOWN`** (default `60s` via `/mafia showdown <seconds>`, test `20s`): teleports all living online players from any dimension to unique spaced spots on the meeting platform. Confined **regardless of `meetingfreeze`**. NOT a meeting: no vote, PvP ON, role items work. **3s no-damage grace**, then showdown timer starts. Reaching `0` with no prior win -> **Innocents WIN (`TOWN_WIN`)**.

## Auto Table & Manual Loading
- 25 individual entries under `auto-table.<6..30>` in `config.yml` (`config-version: 8`, adds `saboteur: 1`, updates borders to formula, adds `features.*` & `scatter-cooldown-seconds`, backs up old config on migration while preserving unrelated user edits).
- `/mafia start auto` applies the matching row for that game only without overwriting manual settings.
- `/mafia settings auto <6-30>` copies that row into manual settings and saves `config.yml` without starting a game.
- OP-only `/mafia revealroles` lists every participant's role and alive/dead status privately during an active game.
