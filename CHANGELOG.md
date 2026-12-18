# Changelog

## 2.0.0 — Rebirth

A full overhaul of Onechunk Odyssey turning it from a chat-command challenge into a polished visual survival experience.

### Added
- **Odyssey Journal UI (`J`):** 4 tabs (`Chapters`, `Daily`, `Map`, `Milestones`) with item icons, progress bars, filters (`Active`/`All`/`Done`), and quest pinning.
- **Compact HUD Tracker (`H`):** shows up to 3 pinned quests (or the next active main quest), ready expansions, and daily progress/countdown.
- **Interactive 2D Chunk Map:** animated pan/zoom map of open chunks and scouted frontier neighbors with relief-shaded biome colors, exact chunk-local water/surface-lava/cave-lava/container dots, handheld-map-style rotated player arrows for all players, and one-click expansion.
- **Smart Chunk Expander Preview & Scout Chip:** color-coded wireframe preview (green = openable, amber = Nether 2×2, red = invalid/no charges) and crosshair biome readout.
- **6 Chapters with Milestone Bonuses:** `I. First Light`, `II. Iron Age`, `III. Deep Earth`, `IV. The Nether`, `V. Free the End`, and optional high-reward `VI. Challenges` (80 main quests, 70 daily quests, and 15 bonus advancements — up to 254 chunks before dailies).
- **World Core (`onechunk:world_core`):** defeating the Ender Dragon now grants a fireproof, enchanted **World Core** to the killer instead of auto-opening the world. Keep expanding chunk by chunk as long as you want, or **Sneak + Right-Click** twice within 10s to restore all hidden chunks permanently. Configurable via `world-core-admin-only` (default `false`). (Admin recovery command: `/onechunk worldcore`.)
- **New Safety Config Options:** `block-build-in-closed-chunks` (default `true`) and `enforce-chunk-boundary` (default `false`).
- **Daily Sweep Bonus & Streak:** finishing all 5 dailies awards bonus chunks and grows the world streak counter.
- **Biome Visit Quest Type (`VISIT_BIOME`):** supports both exact biome IDs and biome tags (with or without leading `#`, e.g., `#minecraft:is_nether` or `minecraft:is_nether`).
- **New Commands:** `/onechunk` (opens UI), `/onechunk ui [tab]`, `/onechunk daily`, `/onechunk rerolldaily`, plus clickable chat shortcut buttons (all opening the Journal tabs directly).
- **Full EN/RU Localization:** chapters, quests, tooltips, keybinds, UI labels, chat messages, titles, and command feedback localized via `en_us.json` and `ru_ru.json` (with optional server overrides in `config/onechunk.json`).
- **Automated Logic Check:** `logicCheck` task wired into `gradlew check` (uses Gson + pure Java logic checks).

### Changed
- Unified codebase, assets, config, and storage under `onechunk` (`com.onechunk`, `config/onechunk.json`, `onechunk_progress.json`, `onechunk_hidden_chunks/`), with automatic reading/migration from legacy `chunkbound_progress.json` and `chunkbound_hidden_chunks/`. (Legacy `chunkbound.json` is detected and logged, not auto-copied.)
- Inventory scanning throttled to every 5 ticks (instead of every tick).
- Restored and unified `1.1.0` features in the public repo: Nether 2×2 mapping, any-order quests, drop/pickup exploit protection, safe surface spawn recovery, and level-up completion sound.

### Fixed
- `/onechunk quest` no longer hides daily quests after finishing the main questline.
- Welcome message now explicitly tells new players to press `[J]` or run `/onechunk quest` / `/onechunk daily`.
- Resolved committed merge conflict markers in `LICENSE`.
- Removed dead `/chunkbound` and missing `СПИСОК ЗАДАНИЙ.txt` references from docs.
- Fixed chunk biome wiping, entity loss, non-atomic `.nbt.gz`/JSON saves, closed-chunk build wipes, Nether blind `y=64` teleports, `World Core` `LightStorage` NPE / Watchdog deadlock, `MAX_JSON_LENGTH` sync cutoff, `edgeCandidate` direction bug, `#`-prefixed tags, `J` close key, `GUI Scale 3–4` UI overlaps, false underground lava dots on the 2D Map, and daily inventory softlocks.

## 1.1.0

- Expanded main/daily quests, Nether 2×2 expansion, any-order main quests, level-up sound, singleplayer leak and void-chunk fixes. (Published on Modrinth; now consolidated into 2.0.0 source.)

## 1.0.0

- Initial public release of Onechunk Odyssey (formerly Chunkbound).
