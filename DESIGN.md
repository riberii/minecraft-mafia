# Minecraft Mafia: Final Design (version 3)

Dec 23, 2026. This file reflects the latest implemented design.

## Target
- One Paper plugin (.jar) for Paper 26.3, Java 25, Gradle with wrapper.
- Any player count (manual/test); `auto` mode supports 6–30 players. Unlimited spectators.
- Fresh vanilla survival world (also supported via `/mafia newgen` keeping the default lobby world untouched).
- Voice chat uses Simple Voice Chat (soft dependency). Runs cleanly without it.

## Roles
| Role | Default (manual) | Notes |
|---|---|---|
| Killer | 5 | Normal survival combat. Cooldown blocks all player-traceable damage. Silent kills (no message). Killers don't know each other. |
| Detective | 2 | Writable notebook (slot 9 / index 8) with reveals showing target's exact role privately while alive. Cannot be dropped, stored, or signed. |
| Doctor | 1 | Shield item (slot 9 / index 8) and `/shield` only (no vitals). Menu lists every participant (alive or dead) identically; shielding a dead player shows the same message and does nothing. |
| Scientist | 1 | Vital signs clock (slot 9 / index 8) and `/vitals` showing alive/dead only. Counts as innocent. |
| Vigilante *(experimental)* | 0 | Manual only (always 0 in auto). Counts as innocent. Can kill `vigilante-kills` (default 1) innocent(s) without countdown; shield pop counts as a kill. |
| Innocent | Everyone else | No ability. |

## Auto Mode (`/mafia start auto`)
Selects **long-game** settings from online listed player count (`6–8`, `9–12`, `13–17`, `18–23`, `24–30`) without overwriting manual settings. Refuses `< 6` or `> 30`. Vigilante is always `0`. Combat tag stays as configured. Editable in `config.yml` under `auto-tiers`.

## Key Rules
- **Grace period:** Blocks **all** damage by default (`grace-block-mode: all`).
- **Dimensions:** Nether and End disabled by default (`/mafia dimension <nether|end> <on|off>`). When enabled, portals link to the current game world's own dimensions.
- **Op safety:** Alive game participants lose op and cannot run `/mafia` even with permissions. Persisted in `suspended-ops.yml`. Restored on death, game stop, server shutdown, or next startup after crash. Spectators keep op; console can always moderate.
- **Start settings & role handbook (slot 8 / index 7):** Every game broadcasts all active settings (without leaking roles). Killers see their exact kill cooldown both at start and live on their action bar while on cooldown. Every player receives a private, protected role-specific handbook in hotbar slot 8 containing their role guide and the exact game settings.
- **Special items:** Detective notebook, Doctor shield, and Scientist vitals spawn in hotbar slot 9 (index 8). Role handbooks (slot 8) and special items (slot 9) are protected against dropping, containers, item frames, armor stands, and signing (notebook). Vanish on death and never drop.
- **Safe teleports & meeting platform:** Flat, protected circular platform built at spawn fitting 30 players. Unique safe spots with solid ground, 2 blocks headroom, no liquids/hazards for every teleport.
- **Voting:** Public by default (`/mafia votemode <public|anonymous>`). Public mode opens a results menu showing who voted for whom and spawns floating text (`→ Name` / `→ Skip`) above each voter for 10 seconds. Voted-out players are teleported to center and executed with a non-damaging lightning effect.
- **Voice during voting:** Living voice stays ON during both discussion and voting by default (`/mafia votevoice <on|off>`).
- **Meetings & corpses:** Floating names above corpses are removed when a meeting is called; head blocks stay. All menus fit 30+ players (up to 54 slots).
- **Disconnects:**
  - Combat logging kills by default (`/mafia combatlog <on|off>`).
  - Disconnecting during a meeting does **not** kill by default (`/mafia meetingdc <on|off>`). Rejoining moves the player to the circle if a meeting is active, or their pre-meeting spot if it ended.
  - `/mafia eliminate <player>` removes an absent player manually.
- **Spectators:** `/tpalive <player>` teleports dead players and spectators to a living player (tab-completed).
- **Handbook:** Written book with rough amounts (no Vigilante) given on join while no game is running, and via `/handbook`. Matches `HANDBOOK.md`.
- **`/mafia newgen`:** Generates a new random-seed overworld, builds the meeting platform, moves everyone with cleared inventories, deletes previous generated worlds (never touching the default lobby world), and moves offline players on join.
