# Configuration

Config file path: `config/onechunk.json` (generated automatically on first world load). Reload changes with `/onechunk reload`.

## Key Options

- `enabled` (`true`) — enables or disables the mod mechanics.
- `starting-radius-chunks` (`0`) — `0` = 1×1 starting chunk, `1` = 3×3 area. Applies to new worlds or `/onechunk reset`.
- `chunks-per-quest` (`1`) — fallback reward if a quest does not specify `reward-chunks`.
- `void-chunk-mode` (`true`) — hides closed chunks into void space (`false` disables chunk hiding).
- `use-world-border` (`false`) — retained for config compatibility; void chunk mode replaces the vanilla world border.
- `scout-enabled` (`true`) — enables biome and surface/cave scouting for frontier neighbors on the 2D Map and HUD chip.
- `world-core-admin-only` (`false`) — when `false`, any player can activate the World Core (with two-step `Sneak + RMB` confirmation); when `true`, requires `onechunk.admin` / OP level `2`.
- `enforce-chunk-boundary` (`false`) — when `true`, periodically teleports players back onto the nearest open chunk if they step past the edge; keep `false` to preserve void-fall risk and edge mining.
- `block-build-in-closed-chunks` (`true`) — blocks placing blocks or emptying buckets inside locked void chunks.
  > **Warning:** setting this to `false` lets players build inside locked void chunks, where structures may be wiped on rejoin/respawn.
- `daily.enabled` (`true`) — toggles daily quests (days count in Minecraft days = 20 real minutes, accelerated by sleeping).
- `daily.quests-per-day` (`5`) — number of daily goals rolled each Minecraft day.
- `daily.reward-chunks` (`1`) — fallback chunks per completed daily quest.
- `daily.sweep-bonus-chunks` (`2`) — bonus chunks for completing all dailies in a day.
- `daily.quests` — daily quest pool (custom additions and deletions are respected across reloads).
- `advancements.enabled` (`true`) & `advancements.special-rewards` — vanilla milestone advancements awarding bonus chunks.
- `chapters` — chapter definitions (`id`, `order`, `title`, `title-key`, `icon-item`, `bonus-chunks`, `accent-color`).
- `quests` — main quest list (tags work with or without a leading `#`, e.g., `minecraft:is_nether` or `#minecraft:is_nether`).
- `messages` — optional `&`-formatted server overrides. Leave `""` (default) to use players' localized `en_us.json` / `ru_ru.json` texts.
- `sounds` — sound event IDs, volume, pitch, and toggle.
