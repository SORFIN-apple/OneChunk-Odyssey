# Changelog

## 2.0.0 — Rebirth

A full overhaul of Onechunk Odyssey turning it from a chat-command challenge into a polished visual survival experience.

### Added
- **Odyssey Journal UI (`J`):** 4 tabs (`Chapters`, `Daily`, `Map`, `Milestones`) with item icons, progress bars, filters (`Active`/`All`/`Done`), and quest pinning.
- **Compact HUD Tracker (`H`):** shows up to 3 pinned quests (or the next active main quest), ready expansions, and daily progress/countdown.
- **Interactive 2D Chunk Map:** pan/zoom map of open chunks and scouted frontier neighbors with biome colors, water/lava/container hints, and one-click expansion.
- **Smart Chunk Expander Preview & Scout Chip:** color-coded wireframe preview (green = openable, amber = Nether 2×2, red = invalid/no charges) and crosshair biome readout.
- **5 Chapters with Milestone Bonuses:** `I. First Light`, `II. Iron Age`, `III. Deep Earth`, `IV. The Nether`, `V. Free the End`.
- **World Core (`onechunk:world_core`):** defeating the Ender Dragon now grants a fireproof, enchanted **World Core** to the killer instead of auto-opening the world. Keep expanding chunk by chunk as long as you want, or **Sneak + Right-Click** the World Core to restore all hidden chunks permanently. (Admin recovery command: `/onechunk worldcore`.)
- **Daily Sweep Bonus & Streak:** finishing all 5 dailies awards bonus chunks and grows the world streak counter.
- **Biome Visit Quest Type (`VISIT_BIOME`):** supports both exact biome IDs and biome tags (e.g., `#minecraft:is_nether`).
- **New Commands:** `/onechunk` (opens UI), `/onechunk ui [tab]`, `/onechunk daily`, `/onechunk rerolldaily`, plus clickable chat shortcut buttons.
- **Full EN/RU Localization:** chapters, quests, tooltips, keybinds, and all UI labels moved to `en_us.json` and `ru_ru.json`.
- **Automated Logic Check:** zero-dependency `logicCheck` task wired into `gradlew check`.

### Changed
- Unified codebase, assets, config, and storage under `onechunk` (`com.onechunk`, `config/onechunk.json`, `onechunk_progress.json`, `onechunk_hidden_chunks/`), with automatic fallback reading from legacy `chunkbound_*` saves/snapshots.
- Inventory scanning throttled to every 5 ticks (instead of every tick).
- Restored and unified `1.1.0` features in the public repo: Nether 2×2 mapping, any-order quests, drop/pickup exploit protection, safe surface spawn recovery, and level-up completion sound.

### Fixed
- `/onechunk quest` no longer hides daily quests after finishing the main questline.
- Welcome message now explicitly tells new players to press `[J]` or run `/onechunk quest` / `/onechunk daily`.
- Resolved committed merge conflict markers in `LICENSE`.
- Removed dead `/chunkbound` and missing `СПИСОК ЗАДАНИЙ.txt` references from docs.

## 1.1.0

- Expanded main/daily quests, Nether 2×2 expansion, any-order main quests, level-up sound, singleplayer leak and void-chunk fixes. (Published on Modrinth; now consolidated into 2.0.0 source.)

## 1.0.0

- Initial public release of Onechunk Odyssey (formerly Chunkbound).
