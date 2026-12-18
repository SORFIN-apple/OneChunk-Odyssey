# Onechunk Odyssey — Rebirth (2.0.0)

Onechunk Odyssey starts you in a single playable chunk surrounded by void. Complete quests across 5 chapters and daily goals, scout neighboring biomes, earn Chunk Expanders, and choose where your world grows next — now with a full **Quest Journal UI**, **HUD tracker**, and **interactive 2D Chunk Map**.

Internal mod id: `onechunk`.

## Requirements

- Minecraft `1.21.1`
- Fabric Loader `>=0.16.0`
- Fabric API
- Java `21`

## What's New in 2.0.0 (Rebirth)

- **Odyssey Journal UI (`J`):** 4-tab dark panel (`Chapters`, `Daily`, `Map`, `Milestones`) with item icons, progress bars, filters, and quest pinning.
- **Compact HUD Tracker (`H`):** pin up to 3 quests (or auto-track your next active goal), ready expansions count, daily progress, and countdown timer.
- **Interactive 2D Chunk Atlas & Biome Scouting:** see open chunks and adjacent locked neighbors tinted by real biome with water/lava/container hints, pan/zoom, and click to expand directly.
- **Smart Chunk Expander Preview:** green = valid neighbor, amber = Nether `2×2` footprint, red = blocked or no charges, plus a live crosshair scout chip.
- **5 Chapters + Bonus Rewards:** `I. First Light`, `II. Iron Age`, `III. Deep Earth`, `IV. The Nether`, `V. Free the End`.
- **Optional World Unbind (`World Core`):** defeating the Ender Dragon grants the fireproof **World Core** to the killer instead of forcing the world open — keep farming chunks forever, or **Sneak + Right-Click** the World Core whenever you want to restore the whole world.
- **Daily Streaks & Daily Sweep Bonus:** complete all 5 daily quests for bonus chunks and build your streak; dailies stay visible even after finishing all chapters.
- **Full EN / RU Localization:** translated UI, chapters, quests, tooltips, and keybinds (`en_us.json`, `ru_ru.json`).
- **Fixed Legacy Issues:** clean `onechunk` mod id and `/onechunk` command, clean Apache-2.0 `LICENSE`, clickable chat shortcuts, and legacy `1.0.0`/`chunkbound` save migration.

## Quick Controls

| Input | Action |
|---|---|
| `J` | Open Odyssey Journal (`Chapters`, `Daily`, `Map`, `Milestones`) |
| `H` | Toggle compact HUD tracker |
| Right-click with `Chunk Expander` | Open the aimed locked neighboring chunk (Overworld or Nether `2×2`) |
| `/onechunk` | Open Odyssey Journal (or status in server console) |
| `/onechunk quest` | Compact active quest list + clickable buttons |
| `/onechunk daily` | Today's 5 daily quests, streak, and reset countdown |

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
