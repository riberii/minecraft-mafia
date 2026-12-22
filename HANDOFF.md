Build the Minecraft Mafia plugin described in DESIGN.md in this folder. Read the whole file first. It is the source of truth for every rule. If something is unclear or seems impossible, ask me before changing a rule.

## Setup
- Paper 26.3, Java 25, Gradle with wrapper (use a Gradle version that supports Java 25). Create the wrapper if it's missing.
- Check the current Paper API and Simple Voice Chat API docs before using them. Don't rely on memory for version numbers or method names.
- Simple Voice Chat is a soft dependency. The plugin must load and play without it.
- Run git init and commit after each stage.

## Before coding
Show me a short plan: class layout, game phase state machine, and how you will do each of these:
- a role symbol only one detective can see
- hidden nametags and an empty tab list
- the trapped, blinded dead player who can't move or see chat
- an anonymous vote menu
- per-phase text and voice chat rules
Wait for my OK.

## Build in stages
1. Project skeleton, config.yml, moderator commands and permissions.
2. Game state machine, roles, timers, teleports, win checks.
3. Killer, medic, detective, graves, sounds.
4. Voting, chat rules, hidden information, protections.
5. Voice chat integration.
6. A short moderator guide (MODERATOR_GUIDE.md).

After each stage: run the build, fix all errors, and tell me what to test in game.

## Quality
- Keep rules (roles, win checks, vote counting, revive eligibility) separate from Bukkit code and unit test them.
- Handle disconnect and rejoin, /mafia stop in every phase, and server shutdown. Never leave a player blind, frozen, muted or with a hidden nametag after a game.
- Never say something works in game unless I have tested it. A successful build only shows that it compiles.
