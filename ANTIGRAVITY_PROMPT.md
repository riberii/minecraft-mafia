Update the existing Minecraft Mafia plugin in this folder (Paper 26.3, Java 25). Make all the changes below, then build, test, commit and push to origin main. These rules override DESIGN.md wherever they differ. Don't wait for plan approval. If something is impossible, do the closest safe version and tell me. Verify Paper and Simple Voice Chat APIs in the current docs before using them.

## 1. /mafia start auto
Pick settings from the number of online players on the player list. Apply them to that game only, without overwriting manual settings. Keep this table editable in config.yml, and show the chosen settings to the moderator. Refuse auto with fewer than 6 or more than 30 players.

| Setting | 6–8 | 9–12 | 13–17 | 18–23 | 24–30 |
|---|---|---|---|---|---|
| Killers | 1 | 2 | 3 | 4 | 5 |
| Detectives | 1 | 1 | 1 | 2 | 2 |
| Doctors | 1 | 1 | 1 | 1 | 2 |
| Scientists | 0 | 1 | 1 | 1 | 1 |
| Reveals per detective | 1 | 2 | 2 | 2 | 2 |
| Shields per doctor | 2 | 2 | 2 | 2 | 2 |
| Border start → end (blocks) | 250 → 50 | 400 → 60 | 500 → 75 | 700 → 100 | 900 → 120 |
| Border shrink (min) | 60 | 90 | 120 | 150 | 180 |
| Grace (min) | 5 | 7 | 8 | 10 | 10 |
| Killer cooldown (min) | 8 | 10 | 10 | 12 | 12 |
| Innocent countdown (min) | 5 | 5 | 5 | 5 | 5 |
| Time between meetings (min) | 15 | 20 | 20 | 20 | 20 |
| Discussion (sec) | 120 | 150 | 180 | 180 | 210 |
| Vote (sec) | 30 | 45 | 45 | 60 | 60 |

The experimental role is always 0 in auto. Combat tag stays as configured.

## 2. Game rules and settings
- Grace blocks ALL damage by default. Migrate existing config.yml files.
- Nether and End are disabled by default. Add /mafia dimension <nether|end> <on|off>. When enabled, portals must link to the current game world's own dimensions.
- /mafia addall runs clearplayers first.
- While alive, players in a game lose op and cannot run /mafia, even with the permission. Restore op when they die, the game ends or the server stops. Save the list to disk so a crash can't lose it. Spectators keep op. The console can always moderate.
- Disconnecting during a meeting does not kill by default. Add /mafia meetingdc <on|off> (default off) to turn deaths on. A rejoining player is moved to where they belong: the circle if a meeting is running, or their pre-meeting spot if it ended.
- Combat logging still kills by default. Add /mafia combatlog <on|off> (default on).
- Add /mafia eliminate <player> so a moderator can remove someone who never comes back.

## 3. Roles
- New role, Scientist: has vitals (/vitals and a right-click item). Add it to /mafia role. Manual default is 1.
- Doctor loses vitals completely and only has shields (/shield and a right-click item). The shield menu lists every player on the game's list except the doctor, alive or dead, and looks identical for both. Nothing may reveal who is dead: placing a shield on a dead player shows the same message and does nothing.
- New experimental role, Vigilante, default 0, set only by hand. Counts as innocent. Can kill 1 innocent without the countdown, adjustable with /mafia vigilantekills <n>. After that the normal rule applies. A shield pop counts as a kill. Put it in MODERATOR_GUIDE.md marked experimental, and never in the in-game handbook or HANDBOOK.md.

## 4. Special items
- Detective notebook, doctor shield item and scientist vitals item all go in the 9th hotbar slot (slot index 8).
- They can't be dropped, stored in containers or frames, or (for the notebook) signed. If a drop is attempted, the item returns to an empty slot. If there is none, it takes a non-hotbar slot and the item from that slot is dropped.
- On death they vanish and never drop.

## 5. Meetings and voting
- Teleport to safe spots only: solid ground, two blocks of headroom, no liquid or hazard, one spot per player. Also build a flat, protected meeting platform at spawn that fits 30 players. Use the same safety check for every other plugin teleport.
- Voting is public by default. Add /mafia votemode <public|anonymous>.
- In public mode, after voting closes: show a results menu with player heads listing who voted for whom, and floating text above each voter's head ("→ Name" or "→ Skip") for 10 seconds. Anonymous mode shows counts only.
- A voted-out player is then teleported to the middle of the circle and executed with a lightning effect and sound that damages nothing else.
- Living voice chat is on during both discussion and voting by default. Add /mafia votevoice <on|off>.
- When a meeting is called, remove the floating names above all corpses. The head blocks stay.
- All menus (vote, results, shield, vitals) must fit 30 players.

## 6. Spectators
Add /tpalive <player> for dead players and spectators, to teleport to a living player, with tab completion. Living players can't use it.

## 7. /mafia newgen
Creates a new overworld with a random seed, builds the meeting platform, moves everyone there with cleared inventories, then deletes the previous generated world. Refuse it during a game. The server's default world can't be unloaded, so keep it as an untouched lobby and never delete it. Only delete worlds this command created, and only after they unload. Players who were offline go to the new world when they join. Warn players first, since generation can lag the server.

## 8. Handbook
Give every player who joins while no game is running a written book explaining the game, and add /handbook to get it again. Use rough amounts ("a few killers", "about 10 minutes"), not exact values. Write the same content to HANDBOOK.md.

## Finish
Update DESIGN.md, README.md, MODERATOR_GUIDE.md, HANDBOOK.md, plugin.yml and config.yml. Add unit tests for the auto table, win checks, vigilante, shields on dead players and disconnect rules. Build, commit, push. Then tell me what changed, anything you couldn't do, and a checklist to test in game. Don't claim anything works in game unless I've tested it.
