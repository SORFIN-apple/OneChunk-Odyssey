# Commands

> Players do **not** need commands for normal gameplay — press **`J`** for the Journal and **`H`** for the HUD.
> Legacy `1.0.0` used `/chunkbound`; `1.1.0+` and `2.0.0` use **`/onechunk`**.

## Player Commands

- `/onechunk` — opens the Odyssey Journal UI (in console: prints status).
- `/onechunk ui [0-3]` — opens the Journal directly to a tab (`0` Chapters, `1` Daily, `2` Map, `3` Milestones).
- `/onechunk status` — shows open chunks, ready charges, chapters, daily progress, and streak.
- `/onechunk quest` — shows a compact list of active main quests with clickable Journal/Daily/Map buttons.
- `/onechunk daily` — shows today's 5 daily quests, bonus progress, and streak.
- `/onechunk expand <north|south|east|west> [1-16]` — spends ready expansion charges in a cardinal direction (max 16 per call).

## Admin / Testing Commands

- `/onechunk tool` — gives yourself a Chunk Expander item.
- `/onechunk worldcore` — gives yourself a World Core (recovery/testing).
- `/onechunk addchunks <1-1000>` — adds ready expansion charges and gives Chunk Expanders.
- `/onechunk completequest` — completes the **first** unfinished main quest in config order.
- `/onechunk rerolldaily` — rolls a fresh set of daily quests immediately (preserves same-day sweep state).
- `/onechunk reload` — reloads `config/onechunk.json` and resyncs players (preserves daily inventory baselines).
- `/onechunk reset` — **irreversibly** resets world progress back to spawn and re-hides surrounding chunks.

## Permissions

Supports **Fabric Permissions API / LuckPerms** automatically (via reflection) with automatic fallback to vanilla OP permission levels when no permissions mod is installed:

- `onechunk.status` (fallback OP level `0`)
- `onechunk.admin` (fallback OP level `2`)
- `onechunk.reload` (fallback OP level `2`)
