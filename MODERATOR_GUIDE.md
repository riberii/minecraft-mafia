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
   - Existing pre-v2 `config.yml` files are automatically migrated (`timers.innocent-countdown-minutes: 10` → `5`, plus `announce-deaths: false` and `discussion-chat: false` added).
4. Grant moderators the permission `mafia.admin` (enabled for operators by default).

---

## 2. Setting Up a Game

Run these commands in-game (or from console, except `/mafia setspawn`):

| Command | Description |
|---|---|
| `/mafia setspawn` | Saves your current spot as spawn and the meeting circle center. |
| `/mafia add <player>` | Adds a player to the persistent player list (kept between games). |
| `/mafia remove <player>` | Removes a player from the player list. |
| `/mafia list` | Shows all listed players, role counts, timers, border, chat/announce flags, and spawn status. |
| `/mafia role killer <count>` | Sets number of killers (default `5`). |
| `/mafia role detective <count>` | Sets number of detectives (default `2`). |
| `/mafia role doctor <count>` | Sets number of doctors (default `1`). Each doctor gets 2 independent shields. Everyone else is an Innocent. |
| `/mafia cooldown <minutes>` | Killer cooldown after a kill or shield pop (default `10`). |
| `/mafia countdown <minutes>` | Innocent-vs-innocent death countdown (default `5`). |
| `/mafia grace <pvp\|all>` | Grace period blocks player-traceable damage only (`pvp`, default) or all damage (`all`). |
| `/mafia shieldpop <teleport\|stay>` | Shield pop from countdown during a meeting teleports inside border (`teleport`, default) or pops in place (`stay`). |
| `/mafia announce <on\|off>` | Public death/role announcements for all causes (default `off`). |
| `/mafia chat <on\|off>` | Living player text chat during discussion only (default `off` — off at all times including meetings). |
| `/mafia meeting <minutes>` | Minutes between meetings (default `60`). |
| `/mafia border <start> <end> <minutes>` | Starting width, ending width, and shrink time (default `1000 100 180`). |

**Start validation:** A game refuses to start if:
- Fewer than 25 (or more than 30) online listed players for `/mafia start`, or fewer than 3 for `/mafia start test`.
- `killer + detective + doctor > player count`.
- `killer >= player count / 2`.

---

## 3. Running & Controlling a Game

| Command | Description |
|---|---|
| `/mafia start` | Starts a normal game (25–30 players, standard timers). |
| `/mafia start test` | Starts a test game (3+ players, short timers from `config.yml`). |
| `/mafia meeting now` | Immediately calls a meeting during grace or survival. |
| `/mafia skip` | Advances to the next phase (Grace → Survival → Discussion → Vote → Tally). |
| `/mafia stop` | Stops the game and restores nametags, tab list, gamerules, border, voice groups, boss bars, and detective displays. |

### Player Commands
| Command | Who can use it |
|---|---|
| `/vote` | Living players during the **Vote** phase (opens or reopens the anonymous vote menu; votes can be changed until time ends). |
| `/shield` | Living **Doctor** only (assigns or moves up to 2 permanent shields; cannot self-shield; Esc cancels moves). |
| `/vitals` | Living **Doctor** only (Among Us–style alive/dead screen with no roles, locations, or causes). |

---

## 4. Phase Flow & Chat/Voice Rules

| Phase | Default Duration | Living Text Chat | Living Voice |
|---|---|---|---|
| **Grace** | 10 min | Off | Proximity |
| **Survival** | 60 min | Off | Proximity |
| **Discussion** | 3 min | **Off** (unless `/mafia chat on`) | Table-wide (everyone hears everyone) |
| **Vote** | 45 s | Off | Muted |

- **Spectators** (non-listed players and dead players) can talk among themselves and hear/read living players. Living players **never** hear or read spectators.
- `/msg`, `/w`, `/tell`, `/whisper`, `/r`, `/reply`, `/me`, `/say`, `/tm`, and `/teammsg` are blocked for non-moderators during a game.
- Nametags remain hidden and the tab list remains empty at all times during a game (including meetings), along with locator bar, death messages, and advancement messages. All are restored on `/mafia stop` or server shutdown.

---

## 5. Key Gameplay Notes

- **Killers:** Normal survival combat. Killers receive **no message** after any kill or shield pop. During grace or killer cooldown, **all** player-traceable damage (melee, projectiles, TNT, potion splashes, area effect clouds, evoker fangs, tameable pets) against any player is cancelled—not just the final blow.
- **Innocents:** Killing another innocent (or popping their shield with a lethal blow) starts a 5-minute on-screen countdown (adjustable with `/mafia countdown`). Killing a killer has no penalty.
- **Detectives:** Start with a writable **Detective Notebook** (2 reveals per game). Right-click a living player with the book to display their exact role above their head—visible **only** to that detective while the target is alive.
- **Doctors:** Each doctor has 2 independent shields. Protected players are **not** notified when shielded, unshielded, or when the doctor dies—they only find out if the shield actually saves them. Shields protect against lethal damage and countdown deaths, teleporting the victim to a safe spot inside the border with a global totem sound and permanently consuming that shield. Shields do **not** block vote-outs, and disappear silently if the owning doctor dies.
- **Deaths & Announcements:** Death announcements are **off by default** for every cause (natural, murder, countdown, vote-out). Neither `killer` nor `innocent` is revealed publicly unless `/mafia announce on` is set. The global wither spawn death sound, meeting vote counts, and the doctor's `/vitals` screen remain active.
- **Disconnects:** Disconnecting **never** counts as death. Players keep their role and state on rejoin, and any active countdown **pauses** while offline and resumes when they reconnect. Players who miss the end of a meeting while offline return to their saved pre-meeting location when they rejoin.
- **Meetings:** Living players teleport to a circle around spawn, no damage or hunger loss occurs, and survivors return to their previous positions (clamped inside the border).
- **Global sounds:** Wither spawn plays on every death; totem pop plays on every shield pop, at equal volume for everyone (customizable in `config.yml`).

---

## 6. Configuration

All defaults, test timers, sounds, border values, role counts, `announce-deaths`, `discussion-chat`, `config-version`, spawn location, and the persistent player list live in `plugins/MinecraftMafia/config.yml`.
