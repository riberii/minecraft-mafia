# Minecraft Mafia (Paper 26.3)

Hardcore survival SMP Mafia plugin for **Paper 26.3** (**Java 25**), supporting **Simple Voice Chat** as an optional soft dependency.

- **[MODERATOR_GUIDE.md](MODERATOR_GUIDE.md)** — Full command reference, auto-scaling table, setup, and moderator notes.
- **[HANDBOOK.md](HANDBOOK.md)** — Player-facing rules matching the in-game `/handbook` book.
- **[DESIGN.md](DESIGN.md)** — Design specification.

---

## Highlights

- **Modes:** `/mafia start auto` (scales 6–30 players from an editable config table without overwriting manual settings), `/mafia start` (manual, any count), and `/mafia start test` (short timers).
- **Roles:** Killer, Detective, Doctor (shields only — dead players shown identically so nothing leaks!), Scientist (vital signs), Innocent, plus optional experimental **Vigilante** (manual only).
- **Protected Special Items:** Detective Notebook, Doctor Shield, and Scientist Vital Signs spawn in hotbar slot 9 (index 8) and cannot be dropped, stored, framed, signed, or dropped on death.
- **Meetings & Voting:** Flat protected 30-player meeting platform at spawn, safe unique spots, public vote results menu + 10 s floating vote text (`→ Name` / `→ Skip`), lightning execution effect, voice ON during both discussion and voting by default (`/mafia votevoice <on|off>`).
- **Op Safety & Dimensions:** Alive participants temporarily lose op (crash-safe `suspended-ops.yml`) and cannot run `/mafia`. Nether and End are off by default (`/mafia dimension <nether|end> <on|off>`) and link to the game world's own dimensions when enabled.
- **World Generation:** `/mafia newgen` creates a fresh random-seed overworld, builds the meeting platform, moves players with cleared inventories & handbook, and deletes previous plugin-created worlds (never touching the default lobby world).
- **Spectator & Player Commands:** `/vote`, `/shield`, `/vitals`, `/tpalive <player>`, `/handbook`.
- **100% Configurable In-Game:** Every setting in `config.yml` can be viewed and edited with `/mafia` commands.

---

## Building & Testing

Requires **Java 25**:

```bash
./gradlew clean build
```

Output JAR: `build/libs/minecraft-mafia-1.0.0.jar`

Pure game rules under `dev.riberii.mafia.core` are unit-tested with JUnit 5 in `src/test/java/dev/riberii/mafia/core/CoreRulesTest.java`.
