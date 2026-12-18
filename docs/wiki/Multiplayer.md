# Multiplayer

Onechunk Odyssey supports dedicated servers and LAN co-op worlds.

- **Client + Server required:** install the jar in `mods/` on both the server and every player's client (custom items and network sync).
- **Shared world progress:** chapters, main quests, daily quests, streaks, opened chunks, `pendingChunks` charge pool, and rewarded advancements are shared by the whole team.
- **Chunk Expander stacks + safe pool:** rewards grant physical `Chunk Expander` stacks to the player who finished the goal while adding to the shared `pendingChunks` pool. Even if stacks burn in lava, teammates can still expand from the 2D Map (`J`) or admins can issue `/onechunk tool`.
- **World Core control:** defeating the Ender Dragon grants `World Core` to the killer (admin recovery: `/onechunk worldcore`). By default any player can trigger irreversible world restoration via double `Sneak + Right-Click`; set `"world-core-admin-only": true` in `config/onechunk.json` to restrict it to `onechunk.admin` / OP level `2`.
- **Per-player HUD pins:** each player pins their own 3 quests (`H` toggles HUD) without affecting teammates.
- **Void & build protection:** placing blocks/emptying buckets in closed chunks is blocked, and players entering closed chunks are moved onto a safe open chunk (including safe fallback platforms in the Nether).
- **Permissions:** supports LuckPerms / Fabric Permissions API automatically with vanilla OP fallback.
