# Onechunk Odyssey — Rebirth (2.0.0)

Onechunk Odyssey starts you in a single playable chunk surrounded by void. Complete quests across 6 chapters (5 story + optional Challenges) and daily goals, scout neighboring biomes, earn Chunk Expanders, and choose where your world grows next — now with a full **Quest Journal UI**, **HUD tracker**, and **interactive 2D Chunk Map**.

Internal mod id: `onechunk`.

## Requirements

- **Required on BOTH client and server** (custom items & network packets)
- Minecraft `1.21.1`
- Fabric Loader `>=0.16.0`
- Fabric API (`>=0.102.0+1.21.1`)
- Java `21`

> **Backup first:** Always back up existing worlds before installing. Onechunk Odyssey voids closed chunks around spawn.

## What's New in 2.0.0 (Rebirth)

- **Odyssey Journal UI (`J`):** 4-tab dark panel (`Chapters`, `Daily`, `Map`, `Milestones`) with item icons, progress bars, filters, quest pinning, and responsive layout across GUI Scales 1–4.
- **Compact HUD Tracker (`H`):** pin up to 3 quests (or auto-track your next active goal), ready charges, daily progress, countdown timer, and crosshair scout chip (water, surface lava lake vs cave lava, loot/containers).
- **Interactive 2D Chunk Map & Honest Biome Scouting:** relief-shaded biome tiles, outer island rim, compass (`N/S/W/E`), rotated handheld-map-style player arrows for all players (also mapped from the Nether), exact chunk-local water/surface-lava/cave-lava/container dots with world coordinates in tooltip, smooth pan/zoom lerp, pulsing frontier borders, and unlock ripple animations.
- **Smart Chunk Expander Preview:** green = valid neighbor, amber = Nether `2×2` footprint, red = blocked or no charges.
- **6 Chapters + Bonus Rewards:** `I. First Light`, `II. Iron Age`, `III. Deep Earth`, `IV. The Nether`, `V. Free the End`, and optional high-reward `VI. Challenges`.
- **Optional World Unbind (`World Core`):** defeating the Ender Dragon grants the fireproof **World Core** to the killer instead of forcing the world open — keep farming chunks forever, or **Sneak + Right-Click twice** (configurable via `world-core-admin-only`) to restore all hidden chunks permanently in a smooth queued pass.
- **Daily Streaks & Daily Bonus:** complete all 5 daily quests for bonus chunks and build your streak; dailies stay visible even after finishing all chapters.
- **EN / RU Localization:** translated UI, chat, titles, commands, chapters, quests, tooltips, and keybinds (`en_us.json`, `ru_ru.json`), with optional server-side overrides in `config/onechunk.json`.
- **Safety & Reliability:** preserves biomes and entities across hidden/restored chunks, atomic `.tmp` + `.bak` writes, closed-chunk build protection, safe Nether respawn platforms, compact palette networking, and C2S rate limiting.

## Quick Controls

| Input | Action |
|---|---|
| `J` | Open / close Odyssey Journal (`Chapters`, `Daily`, `Map`, `Milestones`) |
| `H` | Toggle compact HUD tracker |
| Right-click with `Chunk Expander` | Open the aimed locked neighboring chunk (Overworld or Nether `2×2`) |
| `/onechunk` | Open Odyssey Journal (or status in server console) |

Full command list: [Commands](docs/wiki/Commands.md).

## Build & Verify

```powershell
.\gradlew.bat check build
```

Output jar: `build/libs/OnechunkOdyssey-Fabric-1.21.1-2.0.0.jar`.

## Documentation

- [Getting Started](docs/wiki/Getting-Started.md)
- [Commands](docs/wiki/Commands.md)
- [Configuration](docs/wiki/Configuration.md)
- [Multiplayer](docs/wiki/Multiplayer.md)
- [Troubleshooting](docs/wiki/Troubleshooting.md)
- [Changelog](CHANGELOG.md)
- [Modrinth Listing Notes](docs/MODRINTH.md)

## License

Apache License 2.0 — see [LICENSE](LICENSE).
