# Minecraft Mafia (Paper 26.3)

Hardcore survival SMP Mafia plugin for **Paper 26.3** (**Java 25**), supporting **Simple Voice Chat** as an optional soft dependency.

- **[MODERATOR_GUIDE.md](MODERATOR_GUIDE.md)** — Complete command reference, 25-row auto table, op safety, and setup guide.
- **[HANDBOOK.md](HANDBOOK.md)** — Player-facing rules matching the in-game `/handbook` book.
- **[DESIGN.md](DESIGN.md)** — Design specification (`config-version: 8`).

---

## Highlights

- **4 Impostor Types:** Normal **Killer**, **Mafia Boss** (lodestone compass with live block distance in either hand + right-click target cycling; spins as `"Broken Compass"` when alone or offline in meetings), **Saboteur** (owns the one-time **Lights Out** ability exclusively), and **Sneaky Murderer** (full invisibility via `hidePlayer` hiding armor, items, and detective labels; breaks immediately on combat).
- **Active Gameplay Features:** Periodic **Supply Drops**, impostor **Scatter Charge** (`FIRE_CHARGE` in slot 6, zero damage knockback + 4s Slowness), and Detective **Investigation** (earns reveals over time, 10s LOS hold within 10 blocks) — each toggleable via `/mafia feature <drops|investigate|scatter> <on|off>`.
- **Innocent Roles:** **Detective** (exact role reveal including `Saboteur` & `Tracker`), **Doctor** (`STICK` Protector item + `/shield`, dead players hidden as decoys), **Scientist** (`CLOCK` Vital Signs + `/vitals`), **Tracker** (`RECOVERY_COMPASS`, live coords/distance/own coords for `10s`, `90s` CD, warns target, invisible-safe), **Innocent**, and **Vigilante** (active in auto mode for 9–30 players).
- **Protected Hotbar Layout:** Slot 6 (index `5`) Scatter Charge • Slot 7 (index `6`) Boss Compass / Shadow Cloak • Slot 8 (index `7`) private Role Handbook • Slot 9 (index `8`) Detective / Doctor / Scientist / Tracker / Lights Out (Saboteur only). All role items except the plain handbook are always blocked during meetings with clear messages.
- **Post-Border Endgame:** After the border finishes shrinking, **`FINAL_HUNT`** (`3m`, no more meetings) transitions into **`FINAL_SHOWDOWN`** (`60s`, all living players confined on the platform with 3s damage grace; timeout = **Innocents Win**).
- **25-Row Auto Table & Loader:** `/mafia start auto` picks the exact scenario for `6–30` players (`auto-table.<count>`, including `tracker` and `vigilante`). `/mafia settings auto <6-30>` copies any row into manual settings for quick tweaking.
- **Meetings & Safety:** Protected 30-player meeting platform, confinement during meetings (`/mafia meetingfreeze`), public vote results + 10s floating vote labels, lightning execution, op suspension (`suspended-ops.yml`), OP-only `/mafia revealroles`, `/tpalive`, `/mafia newgen`, and `/handbook`.

---

## Building & Testing

Requires **Java 25**:

```bash
./gradlew clean build
```

Output JAR: `build/libs/minecraft-mafia-1.0.0.jar`

Pure game rules under `dev.riberii.mafia.core` are unit-tested with JUnit 5 in `src/test/java/dev/riberii/mafia/core/CoreRulesTest.java`.
