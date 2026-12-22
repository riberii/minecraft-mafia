# Minecraft Mafia (Paper 26.3)

A hardcore survival SMP Mafia plugin for **Paper 26.3** (**Java 25**) designed for 25–30 players plus unlimited spectators on a fresh vanilla survival world. Supports **Simple Voice Chat** as an optional soft dependency.

See [MODERATOR_GUIDE.md](MODERATOR_GUIDE.md) for the complete setup walkthrough and [DESIGN.md](DESIGN.md) for the design spec.

---

## Features

- **Hardcore Survival Mafia:** Normal gathering, crafting, building, and PvP in a vanilla world with a shrinking world border (`1000 → 100` over 3 hours).
- **Roles:**
  - **Killer** (default `5`): Normal survival combat, 10-minute cooldown after a kill or shield pop (cancels **all** player-traceable damage while on cooldown), silent kills (no message to killers).
  - **Detective** (default `2`): Writable Detective Notebook placed in main inventory (not hotbar) with 2 reveals per game—shows exact role above the target's head to that detective only while the target is alive.
  - **Doctor** (default `1`): 2 independent shields (`/shield`) and an Among Us–style alive/dead screen (`/vitals`). Protected players are **not** notified until a shield actually saves them.
  - **Innocent** (everyone else): Killing another innocent (or popping their shield with a lethal blow) starts a 5-minute on-screen countdown before death.
- **On-Screen Timers:** BossBar timer shows remaining time for Grace Period, next Meeting, Discussion, and Voting, plus BossBar countdowns for innocent-kill penalties and action bar timers for killer cooldown / combat tag.
- **Meetings & Anonymous Voting:** Every 60 minutes (or `/mafia meeting now`), survivors teleport to spawn circle → 3 min discussion → 45 s anonymous changeable vote (`/vote`, counts shown only after close) → survivors return to their previous spots.
- **Anti-Combat-Logging & Disconnect Handling:**
  - Logging out while combat-tagged during survival (default `15 s`) kills the player immediately.
  - Logging out while not in combat is safe (role/state kept, countdown pauses while offline).
  - Players still disconnected when **discussion starts, voting starts, or voting ends** die automatically.
- **Hidden Information & Chat/Voice Control:**
  - Nametags hidden and tab list emptied throughout the game (including meetings).
  - Locator bar, vanilla death messages, advancement messages, and `/msg`/`/me`/`/teammsg`-style commands disabled during games.
  - Living text chat is **on during discussion only** by default (off during grace, survival, and vote; toggle with `/mafia chat <on|off>`).
  - Death announcements and `killer`/`innocent` reveals are **off by default** for every cause (toggle with `/mafia announce <on|off>`).
  - Optional Simple Voice Chat integration: proximity in grace/survival, table-wide in discussion, muted living mics during voting, one-way spectator isolation.
- **Safe Cleanup:** `/mafia stop` and server shutdown always restore nametags, tab list, gamerules, world border, voice groups, BossBars, and detective displays.

---

## Quick Start

1. Build or grab the plugin JAR:
   ```bash
   ./gradlew build
   ```
   Output: `build/libs/minecraft-mafia-1.0.0.jar`
2. Put the JAR into your Paper 26.3 server's `plugins/` folder (and optionally install Simple Voice Chat, opening UDP port `24454`).
3. Start the server once to generate `plugins/MinecraftMafia/config.yml`.
4. Stand at the meeting spot and run:
   ```
   /mafia setspawn
   /mafia add <player>    (repeat for each player)
   /mafia start           (or /mafia start test for short timers)
   ```

---

## Commands Reference

### Moderator Commands (`/mafia`, permission `mafia.admin`)

| Command | Description | Default |
|---|---|---|
| `/mafia add <player>` | Add a player to the persistent player list | — |
| `/mafia remove <player>` | Remove a player from the player list | — |
| `/mafia list` | View players, role counts, timers, and flags | — |
| `/mafia role <killer\|detective\|doctor> <count>` | Set role count | `5 / 2 / 1` |
| `/mafia cooldown <minutes>` | Killer cooldown duration | `10` |
| `/mafia countdown <minutes>` | Innocent-vs-innocent death countdown | `5` |
| `/mafia combattag <seconds>` | Combat-log tag duration (`0` disables) | `15` |
| `/mafia grace <pvp\|all>` | Grace period blocks PvP only or all damage | `pvp` |
| `/mafia shieldpop <teleport\|stay>` | Meeting countdown shield pop behavior | `teleport` |
| `/mafia announce <on\|off>` | Public death/role announcements | `off` |
| `/mafia chat <on\|off>` | Living text chat during discussion only | `on` |
| `/mafia meeting <minutes>` | Interval between meetings | `60` |
| `/mafia meeting now` | Call a meeting immediately | — |
| `/mafia border <start> <end> <minutes>` | World border shrink settings | `1000 100 180` |
| `/mafia setspawn` | Save spawn & meeting circle center | World spawn |
| `/mafia start` | Start a game (any player count, normal timers) | — |
| `/mafia start test` | Start a test game (any player count, short timers) | — |
| `/mafia skip` | Advance to the next phase | — |
| `/mafia stop` | Stop the game and restore server state | — |

### Player Commands

| Command | Access | Description |
|---|---|---|
| `/vote` | Living players during Vote phase | Open/reopen anonymous changeable vote menu |
| `/shield` | Living Doctor only | Assign or move up to 2 independent shields |
| `/vitals` | Living Doctor only | Alive/dead vital signs screen |

---

## Building & Testing

Requires **Java 25** (the Gradle 9.9.4 wrapper handles the build tool):

```bash
./gradlew clean build
```

- Pure game rules (`dev.riberii.mafia.core`) have no Bukkit dependencies and are unit-tested with JUnit 5 in `src/test/java/dev/riberii/mafia/core/CoreRulesTest.java`.
- In-game behavior should be verified on a Paper 26.3 test server before hosting a live game.
