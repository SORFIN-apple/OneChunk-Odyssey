# Configuration

The config file is generated as `config/chunkbound.json`.

## Important Options

- `enabled` - enables or disables the mod.
- `starting-radius-chunks` - starting radius. Default is `0`, which means one chunk.
- `chunks-per-quest` - fallback chunk reward for quests.
- `use-world-border` - legacy helper. Default is `false`.
- `void-chunk-mode` - hides unopened chunks as void. Default is `true`.
- `daily.enabled` - enables daily quests.
- `daily.quests-per-day` - daily quest count. Default is `5`.
- `advancements.enabled` - enables selected advancement rewards.

## Quest Types

- `MINE_BLOCK`
- `COLLECT_ITEM`
- `CRAFT_ITEM`
- `KILL_MOB`
- `ADVANCEMENT`

Item and craft quests count gained progress over time, so dropping and picking up the same stack should not duplicate progress.

