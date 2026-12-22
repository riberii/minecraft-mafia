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

Every single `config.yml` setting is adjustable via command (see [MODERATOR_GUIDE.md](MODERATOR_GUIDE.md) for the complete handbook).

| Command | Description | Default |
|---|---|---|
| `/mafia add <player>` / `addall` | Add one player or all online players to the list | — |
| `/mafia remove <player>` / `clearplayers` | Remove one player or clear the list | — |
| `/mafia list [test]` | View players and all settings (`test` for test timers) | — |
| `/mafia role <killer\|detective\|doctor> <count>` | Set role count | `5 / 2 / 1` |
| `/mafia reveals <count>` / `shields <count>` | Set detective reveals / doctor shields | `2 / 2` |
| `/mafia grace <pvp\|all>` / `grace time <min>` | Grace mode / grace duration (`0` disables) | `pvp` / `10` |
| `/mafia cooldown <minutes>` | Killer cooldown duration (`0` disables) | `10` |
| `/mafia countdown <minutes>` | Innocent-vs-innocent countdown (`0` disables) | `5` |
| `/mafia combattag <seconds>` | Combat-log tag duration (`0` disables) | `15` |
| `/mafia meeting <minutes\|now>` | Meeting interval or call a meeting now | `60` |
| `/mafia discussion <seconds>` / `votetime <seconds>` | Discussion / voting durations | `180 / 45` |
| `/mafia testtimer <grace\|cooldown\|countdown\|meeting\|discussion\|vote> <sec>` | Customize test-mode timers | `15/30/30/60/30/20` |
| `/mafia shieldpop <teleport\|stay>` | Meeting countdown shield pop behavior | `teleport` |
| `/mafia announce <on\|off>` | Public death/role announcements | `off` |
| `/mafia chat <on\|off>` | Living text chat during discussion only | `on` |
| `/mafia border <start> <end> <minutes>` | Set border shrink (or `border <start\|end\|minutes> <val>`) | `1000 100 180` |
| `/mafia circleradius <blocks>` | Meeting teleport circle radius | `5.0` |
| `/mafia sound <death\|shieldpop> <sound\|volume\|pitch\|test> [val]` | Configure or preview global sounds | wither / totem |
| `/mafia setspawn` / `clearspawn` | Set custom spawn or reset to world default | World spawn |
| `/mafia reload` | Reload `config.yml` from disk | — |
| `/mafia start [test]` | Start a game (any player count; `test` uses short timers) | — |
| `/mafia skip` / `stop` | Advance phase / stop game and restore state | — |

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
