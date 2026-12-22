# Minecraft Mafia — Moderator Guide

This plugin runs a hardcore survival SMP Mafia game on **Paper 26.3** (Java 25).  
It does **not** reset worlds—create a fresh survival world for each game.

---

## 1. Installation

1. Copy `build/libs/minecraft-mafia-1.0.0.jar` into your server's `plugins/` folder.
2. *(Recommended)* Install **Simple Voice Chat** on the server and have players install the matching client mod.
   - Make sure your host opens the UDP voice chat port (default `24454/udp`, configured in `plugins/voicechat/voicechat-server.properties`).
   - The plugin also runs cleanly **without** Simple Voice Chat if moderators handle muting in Discord.
3. Start the server once to generate `plugins/MinecraftMafia/config.yml`.
   - Older `config.yml` files are automatically migrated to `config-version: 3` (`innocent-countdown-minutes: 10` → `5`, `announce-deaths: false`, `discussion-chat: true`, `timers.combat-tag-seconds: 15`, `abilities.doctor-shields: 2`).
4. Grant moderators the permission `mafia.admin` (enabled for operators by default).

---

## 2. Moderator Commands (`/mafia ...`, requires `mafia.admin`)

Run these in-game or from console (except `/mafia setspawn`, which must be run in-game):

| Command | Description | Default |
|---|---|---|
| `/mafia setspawn` | Saves your current spot as spawn and the meeting circle center. | World spawn |
| `/mafia add <player>` | Adds a player to the persistent player list (kept between games). | — |
| `/mafia remove <player>` | Removes a player from the player list. | — |
| `/mafia list` | Shows listed players, role counts, timers, combat tag, border, chat/announce flags, and spawn status. | — |
| `/mafia role killer <count>` | Sets number of killers. | `5` |
| `/mafia role detective <count>` | Sets number of detectives. | `2` |
| `/mafia role doctor <count>` | Sets number of doctors (2 independent shields each). Everyone else is an Innocent. | `1` |
| `/mafia cooldown <minutes>` | Killer cooldown after a kill or shield pop. | `10` |
| `/mafia countdown <minutes>` | Innocent-vs-innocent death countdown. | `5` |
| `/mafia combattag <seconds>` | Combat-log tag duration during survival (`0` disables). | `15` |
| `/mafia grace <pvp\|all>` | Grace period blocks player-traceable damage only (`pvp`) or all damage (`all`). | `pvp` |
| `/mafia shieldpop <teleport\|stay>` | Countdown shield pop during a meeting teleports inside border (`teleport`) or pops in place (`stay`). | `teleport` |
| `/mafia announce <on\|off>` | Public death/role announcements for all causes. | `off` |
| `/mafia chat <on\|off>` | Living player text chat during **discussion only** (off in grace, survival, vote). | `on` |
| `/mafia meeting <minutes>` | Minutes between meetings. | `60` |
| `/mafia meeting now` | Immediately calls a meeting during grace or survival. | — |
| `/mafia border <start> <end> <minutes>` | Starting width, ending width, and shrink duration. | `1000 100 180` |
| `/mafia start` | Starts a normal game (25–30 online listed players, standard timers). | — |
| `/mafia start test` | Starts a test game (3+ online listed players, short timers from `config.yml`). | — |
| `/mafia skip` | Advances to the next phase (`GRACE` → `SURVIVAL` → `DISCUSSION` → `VOTE` → `TALLY`). | — |
| `/mafia stop` | Stops the game and restores nametags, tab list, gamerules, border, voice groups, BossBars, and detective displays. | — |

**Start validation:** A game refuses to start if:
- Fewer than 25 (or more than 30) online listed players for `/mafia start`, or fewer than 3 for `/mafia start test`.
- `killer + detective + doctor > player count`.
- `killer >= player count / 2`.

---

## 3. Player Commands

| Command | Who can use it | Description |
|---|---|---|
| `/vote` | Living players during **Vote** | Opens or reopens the anonymous vote menu (votes can be changed until time ends). |
| `/shield` | Living **Doctor** only | Assigns or moves up to 2 permanent independent shields (cannot self-shield; Esc cancels moves). |
| `/vitals` | Living **Doctor** only | Among Us–style alive/dead screen with no roles, locations, or causes. |

Blocked for non-moderators during a game: `/msg`, `/w`, `/tell`, `/whisper`, `/r`, `/reply`, `/me`, `/say`, `/tm`, `/teammsg` (including namespaced variants like `/minecraft:msg`).

---

## 4. Phase Flow, Timers & Chat/Voice Rules

An on-screen **BossBar timer** is shown to all players during every active phase:
- **Grace:** Yellow — `Grace period ends in ...`
- **Survival:** Blue — `Next meeting in ...`
- **Discussion:** Green — `Discussion ends in ...`
- **Vote:** Purple — `Voting ends in ...`

| Phase | Default Duration | Living Text Chat | Living Voice |
|---|---|---|---|
| **Grace** | 10 min | Off | Proximity |
| **Survival** | 60 min | Off | Proximity |
| **Discussion** | 3 min | **On** (toggle via `/mafia chat <on\|off>`) | Table-wide (everyone hears everyone) |
| **Vote** | 45 s | Off | Muted |

- **Spectators** (non-listed players and dead players) can talk among themselves and hear/read living players. Living players **never** hear or read spectators.
- Nametags remain hidden and the tab list remains empty at all times during a game (including meetings), along with locator bar, death messages, and advancement messages. All are restored on `/mafia stop` or server shutdown.

---

## 5. Key Gameplay Notes

- **Killers:** Normal survival combat. Killers receive **no message** after any kill or shield pop. During grace or killer cooldown, **all** player-traceable damage (melee, projectiles, TNT, potion splashes, area effect clouds, evoker fangs, tameable pets) against any player is cancelled—not just the final blow.
- **Innocents:** Killing another innocent (or popping their shield with a lethal blow) starts a 5-minute on-screen BossBar countdown (adjustable with `/mafia countdown`). Killing a killer has no penalty.
- **Anti-combat-logging:** During survival, any non-cancelled player-vs-player damage (including projectiles, TNT, harmful potions/clouds, fangs, pets) tags both players in combat for 15 seconds (configurable via `/mafia combattag <seconds>`, action bar warning shown). Logging out while combat-tagged kills the player automatically (drops items, spawns head, plays global death sound). Logging out while not in combat is safe.
- **Disconnects & Meetings:**
  - If a player disconnects while **not** in combat and rejoins before the next meeting starts, they keep their role and state, and any active innocent countdown pauses while offline and resumes on rejoin.
  - Any player still disconnected when **discussion starts, voting starts, or voting ends** dies automatically (preventing glitches and stuck rounds).
- **Detectives:** Start with a writable **Detective Notebook** placed in the **main inventory (slots 9–35)** rather than the hotbar so it isn't accidentally shown when the game starts. Has 2 reveals per game: right-click a living player with the book to display their exact role above their head—visible **only** to that detective while the target is alive.
- **Doctors:** Each doctor has 2 independent shields. Protected players are **not** notified when shielded, unshielded, or when the doctor dies—they only find out if the shield actually saves them. Shields protect against lethal damage and countdown deaths, teleporting the victim to a safe spot inside the border with a global totem sound and permanently consuming that shield. Shields do **not** block vote-outs, and disappear silently if the owning doctor dies.
- **Deaths & Announcements:** Death announcements are **off by default** for every cause (natural, murder, countdown, vote-out, combat-log, disconnect). Neither `killer` nor `innocent` is revealed publicly unless `/mafia announce on` is set. The global wither spawn death sound, meeting vote counts, and the doctor's `/vitals` screen remain active.
- **Meetings:** Living players teleport to a circle around spawn, no damage or hunger loss occurs, and survivors return to their previous positions (clamped inside the border).
- **Global sounds:** Wither spawn plays on every death; totem pop plays on every shield pop, at equal volume for everyone (customizable in `config.yml`).

---

## 6. Configuration (`plugins/MinecraftMafia/config.yml`)

```yaml
config-version: 3
roles:
  killer: 5
  detective: 2
  doctor: 1
abilities:
  detective-reveals: 2
  doctor-shields: 2
timers:
  grace-minutes: 10
  killer-cooldown-minutes: 10
  innocent-countdown-minutes: 5
  combat-tag-seconds: 15
  meeting-interval-minutes: 60
  discussion-seconds: 180
  vote-seconds: 45
test-timers:
  grace-seconds: 15
  killer-cooldown-seconds: 30
  innocent-countdown-seconds: 30
  meeting-interval-seconds: 60
  discussion-seconds: 30
  vote-seconds: 20
grace-block-mode: pvp
meeting-shield-pop-teleport: true
announce-deaths: false
discussion-chat: true
border:
  start: 1000
  end: 100
  shrink-minutes: 180
meeting-circle-radius: 5.0
sounds:
  death:
    sound: entity.wither.spawn
    volume: 1.0
    pitch: 1.0
  shield-pop:
    sound: item.totem.use
    volume: 1.0
    pitch: 1.0
```
