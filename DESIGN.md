# Minecraft Mafia: Final Design (version 4)

Dec 24, 2026. Reflects the latest implemented design (`config-version: 6`).

## Target
- Paper 26.3, Java 25, Gradle with wrapper.
- Manual/test: any player count >= 1. Auto mode: 6–30 players (`auto-table.<6..30>`). Unlimited spectators.
- Simple Voice Chat soft dependency. Runs cleanly without it.

## Impostor Team (all count as killers)
Total impostors set via `/mafia role killer <n>`. Subtypes sit inside that total (`boss + sneaky <= total`; with 1 impostor, he is the boss).
- **Killer:** normal impostor, no extra ability.
- **Mafia Boss** (default `1` whenever total >= 1, `/mafia role boss <0|1>`): gets a protected **Boss Compass** (slot index 6) using lodestone target (`isLodestoneTracked = false`) pointing to the nearest other living online impostor in the same world. Spins as `"Broken Compass"` when no target exists. Direction only.
- **Sneaky Murderer** (manual default `1`, `/mafia role sneaky <n>`): gets a protected **Shadow Cloak** (slot index 6). Right-click during `SURVIVAL` (not combat-tagged) to become fully invisible to all living players (`hidePlayer`, hiding armor/items/particles + detective role labels) for `20s` (CD `180s`, `/mafia sneaky <duration|cooldown> <seconds>`). Ends immediately on combat, meeting start, death, disconnect, stop, or shutdown.
- **Shared Impostor Features:**
  - **No kill cooldown by default** (`0` in manual, test, and auto). Adjustable via `/mafia cooldown <minutes>`. Shows `"No cooldown"` when 0.
  - **Lights Out** (slot index 8): single team use per game. Blinds every living non-impostor for `15s` (`/mafia lightsout <seconds>`, `0` disables). Milk-proof. Removed from all impostors (including offline on rejoin) once used; only living impostors notified. Cleared on meeting/stop/shutdown.
  - **Damage multiplier:** `1.25x` default (`/mafia killerdamage <1.0-2.0>`) on melee and own projectiles vs players only, applied before lethal/shield checks.

## Innocent Team
- **Detective** (manual default `2`): `WRITABLE_BOOK` (slot index 8). Shows exact impostor type (`KILLER`, `MAFIA BOSS`, `SNEAKY MURDERER`) privately above living targets. Blocked during meetings by default (`/mafia meetingreveal <on|off>`).
- **Doctor** (manual default `1`): **`BARRIER` Protector item** (slot index 8) + `/shield` only (no vitals). Lists every participant (alive or dead) identically; shielding a dead player uses a silent decoy slot and shows the same message.
- **Scientist** (manual default `1`): `CLOCK` Vital Signs item (slot index 8) + `/vitals`. Alive/dead only.
- **Vigilante *(experimental)*** (manual default `0`, always `0` in auto): counts as innocent; configurable free innocent kills (`/mafia vigilantekills <n>`, default `1`). Shield pop counts as a kill.
- **Innocent:** no special ability. Innocent-vs-innocent countdown defaults to `1 minute` across all modes.

## Hotbar Layout & Item Protection
- **Slot 7 (index 6):** Boss Compass (`COMPASS`) or Shadow Cloak (`PHANTOM_MEMBRANE`).
- **Slot 8 (index 7):** Private Role Handbook (`WRITTEN_BOOK`).
- **Slot 9 (index 8):** Detective Notebook (`WRITABLE_BOOK`), Doctor Protector (`BARRIER`), Scientist Vital Signs (`CLOCK`), or Lights Out (`ECHO_SHARD`).
- All protected against dropping, containers, item frames, armor stands, and signing (notebook). Vanish on death and never drop.

## Meetings, Voting & Platform
- Flat, protected circular platform at spawn (diameter 23, fits 30 players).
- Living players confined to the platform during meetings by default (`/mafia meetingfreeze <on|off>`): blocks walking/jumping out, building out, elytra, vehicles, ender pearls, chorus fruit, wind charges. Plugin teleports still work. Spectators unrestricted.
- Voting is `public` by default (`/mafia votemode <public|anonymous>`): results menu + floating text (`→ Name` / `→ Skip`) for 10s. Voted-out player teleported to center with non-damaging lightning effect.
- Living voice ON during both discussion and voting by default (`/mafia votevoice <on|off>`).

## Auto Table & Manual Loading
- 25 individual entries under `auto-table.<6..30>` in `config.yml` (`config-version: 6`, backs up old config on migration and removes `auto-tiers`).
- `/mafia start auto` applies the matching row for that game only without overwriting manual settings.
- `/mafia settings auto <6-30>` copies that row into manual settings and saves `config.yml` without starting a game.
- OP-only `/mafia revealroles` lists every participant's role and alive/dead status privately during an active game.
