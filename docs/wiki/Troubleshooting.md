# Troubleshooting

## Old `/chunkbound` command does not work
In `1.1.0+` and `2.0.0`, the command is **`/onechunk`**. Press **`J`** to open the Odyssey Journal, or run `/onechunk quest` / `/onechunk daily`.

## I cannot open a neighboring chunk from the Map
- Make sure you have at least `1 ready` expansion chunk (complete a quest, daily, or advancement).
- You can only expand **cardinally adjacent** chunks (North, South, East, West) — not diagonals.

## Hidden chunks look like plains / void on older `1.0.0` worlds
`2.0.0` reads legacy `chunkbound_progress.json` and `chunkbound_hidden_chunks/` automatically and populates biome scouting for frontier neighbors on join.

## Fresh world spawn feels wrong
Run `/onechunk reset` (OP level 2) to re-anchor the starting chunk cleanly around a safe surface spot.
