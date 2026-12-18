# Troubleshooting

## Old `/chunkbound` command does not work
In `1.1.0+` and `2.0.0`, the command is **`/onechunk`**. Press **`J`** to open or close the Odyssey Journal.

## I cannot open a neighboring chunk from the Map
- Make sure you have at least `1` ready charge (complete a quest, daily, or advancement).
- You can only expand **cardinally adjacent** chunks (North, South, East, West) — not diagonals.
- Chunk expansion only works in the Overworld and Nether (not the End).

## My Chunk Expander burned in lava / a teammate used the charges
The shared world `pendingChunks` pool backs all stacks. If your item burned in lava, you can still expand from the 2D Map (`J`) or ask an admin for `/onechunk tool`. If the pool is `0`, complete another quest to gain more charges.

## I lost the World Core
`World Core` is fireproof, but can fall into the End void. An admin can restore one with `/onechunk worldcore`.

## Hidden chunks on old `1.0.0` worlds / legacy scout tooltip
`2.0.0` migrates `chunkbound_progress.json` (including `min/max` bounds) and reads `chunkbound_hidden_chunks/` automatically. Old v3 snapshots did not separate surface lava lakes from underground cave lava, so they are labeled honestly as *"Old scan"* in the map tooltip.

## Why did the orange lava dot disappear on some chunks?
`2.0.0` separates **surface lava lakes** (bright pulsing orange marker) from **underground cave lava** (small dim ember dot + `Y~` coordinate in the tooltip), so a single deep block at `Y=-54` no longer misleads you.

## Fresh world spawn feels wrong / I have no trees
Quests can be completed in **any order** — browse Chapters or Daily in `J`. Admins can re-anchor a fresh world with `/onechunk reset` (OP level 2).

## Do players need to install the mod on their client?
Yes — Onechunk Odyssey is required on **both client and server** (Minecraft `1.21.1`, Fabric API, Java `21`).
