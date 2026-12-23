# Minecraft Mafia (Paper 26.3)

Hardcore survival SMP Mafia plugin for **Paper 26.3** (**Java 25**), supporting **Simple Voice Chat** as an optional soft dependency.

- **[MODERATOR_GUIDE.md](MODERATOR_GUIDE.md)** — Complete command reference, 25-row auto table, op safety, and setup guide.
- **[HANDBOOK.md](HANDBOOK.md)** — Player-facing rules matching the in-game `/handbook` book.
- **[DESIGN.md](DESIGN.md)** — Design specification (`config-version: 6`).

---

## Highlights

- **3 Impostor Types:** Normal **Killer**, **Mafia Boss** (lodestone compass pointing to nearest other living impostor; spins as `"Broken Compass"` when alone), and **Sneaky Murderer** (full invisibility via `hidePlayer` hiding armor, items, and detective labels; breaks immediately on combat).
- **Lights Out & Impostor Buff:** Shared single-use **Lights Out** ability blinds all living innocents (milk-proof, cleared at meetings). Impostors deal `1.25x` melee/projectile damage to players by default (`/mafia killerdamage <1.0-2.0>`). **No kill cooldown by default** (`0`).
- **Innocent Roles:** **Detective** (exact impostor type reveal, blocked during meetings by default), **Doctor** (`BARRIER` Protector item + `/shield`, dead players hidden as decoys), **Scientist** (`CLOCK` Vital Signs + `/vitals`), **Innocent**, and optional experimental **Vigilante** (manual only).
- **Protected Hotbar Layout:** Slot 7 (index `6`) Boss Compass / Shadow Cloak • Slot 8 (index `7`) private Role Handbook • Slot 9 (index `8`) Detective / Doctor / Scientist / Lights Out item.
- **25-Row Auto Table & Loader:** `/mafia start auto` picks the exact scenario for `6–30` players (`auto-table.<count>`). `/mafia settings auto <6-30>` copies any row into manual settings for quick tweaking.
- **Meetings & Safety:** Protected 30-player meeting platform, confinement during meetings (`/mafia meetingfreeze`), public vote results + 10s floating vote labels, lightning execution, op suspension (`suspended-ops.yml`), OP-only `/mafia revealroles`, `/tpalive`, `/mafia newgen`, and `/handbook`.

---

## Building & Testing

Requires **Java 25**:

```bash
./gradlew clean build
```

Output JAR: `build/libs/minecraft-mafia-1.0.0.jar`

Pure game rules under `dev.riberii.mafia.core` are unit-tested with JUnit 5 in `src/test/java/dev/riberii/mafia/core/CoreRulesTest.java`.
