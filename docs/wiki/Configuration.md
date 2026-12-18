# Configuration

Config file path: `config/onechunk.json` (generated automatically on first world load).

## Key Options

- `enabled` (`true`) — enables or disables the mod mechanics.
- `starting-radius-chunks` (`0`) — `0` = single 1×1 starting chunk, `1` = 3×3 area.
- `chunks-per-quest` (`1`) — fallback reward if a quest does not set `reward-chunks`.
- `scout-enabled` (`true`) — enables biome scouting for frontier neighbors on the 2D Map and HUD chip.
- `daily.enabled` (`true`) — toggles daily quests.
- `daily.quests-per-day` (`5`) — number of daily goals rolled each Minecraft day.
- `daily.reward-chunks` (`1`) — fallback chunks per completed daily quest.
- `daily.sweep-bonus-chunks` (`2`) — bonus chunks awarded for completing all dailies in a day (also increments the streak).
- `advancements.enabled` (`true`) & `advancements.special-rewards` — vanilla milestone advancements awarding bonus chunks.
- `chapters` — chapter definitions (`id`, `order`, `title`, `title-key`, `icon-item`, `bonus-chunks`, `accent-color`).
- `quests` — main quest list (custom additions are preserved across reloads).
- `messages` & `sounds` — customizable `&`-formatted messages and sound IDs.
