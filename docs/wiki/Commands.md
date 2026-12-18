# Commands

> Note: In `1.0.0` the root command was `/chunkbound`. In `1.1.0+` and `2.0.0` it is **`/onechunk`**.

## Player Commands

- `/onechunk` — opens the Odyssey Journal UI (in console: shows status).
- `/onechunk ui [0-3]` — opens the Journal directly to a tab (`0` Chapters, `1` Daily, `2` Map, `3` Milestones).
- `/onechunk status` — shows open chunks, ready expansions, chapters, daily progress, and streak.
- `/onechunk quest` — shows a compact list of active main quests with clickable Journal/Daily buttons.
- `/onechunk daily` — shows today's 5 daily quests, Daily Sweep bonus, and streak (works even after completing all main quests).
- `/onechunk expand <north|south|east|west> [amount]` — spends ready expansion chunks in a direction without using the item or map.

## Admin / Testing Commands

- `/onechunk tool` — gives yourself a Chunk Expander.
- `/onechunk worldcore` — gives yourself a World Core (recovery/testing).
- `/onechunk addchunks <amount>` — adds ready expansion chunks and gives Chunk Expanders.
- `/onechunk completequest` — completes the first unfinished main quest.
- `/onechunk rerolldaily` — rolls a fresh set of daily quests immediately.
- `/onechunk reload` — reloads `config/onechunk.json` and resyncs players.
- `/onechunk reset` — resets world progress back to the spawn chunk.

## Permissions

- `onechunk.status` (default level 0)
- `onechunk.admin` (default level 2)
- `onechunk.reload` (default level 2)
