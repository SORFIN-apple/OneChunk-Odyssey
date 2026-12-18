# Modrinth Listing (2.0.0 — Rebirth)

## Summary

Start in a single chunk surrounded by void. Complete quests across 6 chapters (5 story + optional Challenges) and daily goals, scout biomes and surface lava lakes on an animated 2D Chunk Map, and expand your world — now with a full Quest Journal UI (`J`), compact HUD (`H`), EN/RU localization, and optional `World Core` endgame.

## Body

### Highlights
- **Odyssey Journal (`J`):** 4 tabs (`Chapters`, `Daily`, `Map`, `Milestones`) with icons, filters, progress bars, and click-to-pin tracking.
- **Animated 2D Chunk Map:** relief-shaded biome tiles, compass, rotated handheld-map-style player arrows for all players (also mapped from the Nether), exact chunk-local water/surface-lava/cave-lava/container dots with world coordinates in tooltip, smooth pan/zoom, pulsing borders, and unlock ripple effects.
- **Smart Chunk Expander Preview:** hold a `Chunk Expander` and aim at any neighboring chunk (green = openable, amber = Nether `2×2`, red = blocked/empty).
- **World Core (`onechunk:world_core`):** defeating the Ender Dragon rewards the fireproof World Core. Keep expanding chunk by chunk forever, or **Sneak + Right-Click twice** to permanently restore the whole world (configurable via `world-core-admin-only`).
- **Full EN / RU Localization:** UI, chat, titles, commands, tooltips, chapters, and quests.

### Requirements & Installation
- **Required on BOTH client and server** (contains custom items and networking).
- Minecraft **`1.21.1`** · Fabric Loader **`>=0.16.0`** · Fabric API **`>=0.102.0+1.21.1`** · Java **`21`**.
- Drop the jar into `mods/` on client and server. **Always back up your world first** — Onechunk Odyssey voids closed chunks around spawn. Recommended on a **fresh world**.

### Controls
- **`J`** — Open / close Odyssey Journal
- **`H`** — Toggle compact Quest HUD
- **Right-click with `Chunk Expander`** — Expand the aimed locked neighbor (Overworld or Nether `2×2`)
- **Click any quest card** — Pin/unpin to HUD (max 3)

### Upgrading from 1.0.0 / Chunkbound
Back up your world folder first. `2.0.0` automatically migrates `chunkbound_progress.json` (including rectangular `min/max` bounds) and reads legacy `chunkbound_hidden_chunks/` snapshots. Legacy `chunkbound.json` is not auto-copied; edit the fresh `config/onechunk.json` if you have custom settings.

### Fallback & Admin Commands
No commands are required for normal gameplay. Fallback/admin commands: `/onechunk`, `/onechunk ui [0-3]`, `/onechunk status`, `/onechunk quest`, `/onechunk daily`, `/onechunk expand <north|south|east|west> [1-16]`, `/onechunk tool`, `/onechunk worldcore`, `/onechunk addchunks <1-1000>`, `/onechunk rerolldaily`, `/onechunk reload`, `/onechunk reset`.

## Release Checklist
- [ ] Attach 3–4 screenshots/GIFs (Journal Chapters, animated 2D Map, SmartChunkPreview, World Core).
- [x] Version number: `2.0.0+mc1.21.1`
- [x] Version title: `Onechunk Odyssey 2.0.0 — Rebirth`
- [x] Game version: `1.21.1` (Fabric)
- [x] Dependencies: Fabric API (required), Java 21
