package com.onechunk.util;

import java.util.Set;
import java.util.function.BiPredicate;

public final class ChunkMath {
    public static final double EXPAND_RAY_DISTANCE = 96.0D;
    public static final double EXPAND_RAY_STEP = 0.5D;
    public static final double MIN_HORIZ_LOOK = 0.05D;

    private ChunkMath() {
    }

    public static long pack(int x, int z) {
        return (((long) x) << 32) ^ (z & 0xFFFFFFFFL);
    }

    public static String chunkKey(int x, int z) {
        return x + "," + z;
    }

    public static int[] parseChunkKeyOrNull(String key) {
        if (key == null) return null;
        int comma = key.indexOf(',');
        if (comma <= 0 || comma >= key.length() - 1) return null;
        try {
            return new int[]{
                    Integer.parseInt(key.substring(0, comma)),
                    Integer.parseInt(key.substring(comma + 1))
            };
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static int netherBaseChunk(double centerCoord) {
        return (int) Math.floor((centerCoord / 8.0D) / 16.0D);
    }

    public static int[] overworldChunkForNether(int netherX, int netherZ, int centerChunkX, int centerChunkZ, int netherBaseX, int netherBaseZ) {
        int owX = centerChunkX + Math.floorDiv(netherX - netherBaseX, 2);
        int owZ = centerChunkZ + Math.floorDiv(netherZ - netherBaseZ, 2);
        return new int[]{owX, owZ};
    }

    public static int[] netherStartForOverworld(int owX, int owZ, int centerChunkX, int centerChunkZ, int netherBaseX, int netherBaseZ) {
        int nx = netherBaseX + (owX - centerChunkX) * 2;
        int nz = netherBaseZ + (owZ - centerChunkZ) * 2;
        return new int[]{nx, nz};
    }

    public static boolean isAdjacentToOpen(int x, int z, BiPredicate<Integer, Integer> isOpen) {
        return isOpen.test(x + 1, z)
                || isOpen.test(x - 1, z)
                || isOpen.test(x, z + 1)
                || isOpen.test(x, z - 1);
    }

    public static int floorChunk(double blockCoord) {
        return (int) Math.floor(blockCoord / 16.0D);
    }

    public static int[] raycastTarget(
            double startX,
            double startZ,
            double lookX,
            double lookZ,
            boolean inNether,
            int centerChunkX,
            int centerChunkZ,
            int netherBaseX,
            int netherBaseZ,
            BiPredicate<Integer, Integer> isOpen,
            boolean requireOpenable
    ) {
        double horiz = Math.sqrt(lookX * lookX + lookZ * lookZ);
        if (horiz < MIN_HORIZ_LOOK) return null;

        double dx = lookX / horiz;
        double dz = lookZ / horiz;
        int startCx = floorChunk(startX);
        int startCz = floorChunk(startZ);
        int[] startOw = inNether
                ? overworldChunkForNether(startCx, startCz, centerChunkX, centerChunkZ, netherBaseX, netherBaseZ)
                : new int[]{startCx, startCz};

        int[] firstClosed = null;
        for (double dist = 0.0D; dist <= EXPAND_RAY_DISTANCE; dist += EXPAND_RAY_STEP) {
            int cx = floorChunk(startX + dx * dist);
            int cz = floorChunk(startZ + dz * dist);
            int[] ow = inNether
                    ? overworldChunkForNether(cx, cz, centerChunkX, centerChunkZ, netherBaseX, netherBaseZ)
                    : new int[]{cx, cz};
            if (ow[0] == startOw[0] && ow[1] == startOw[1]) continue;
            if (isOpen.test(ow[0], ow[1])) continue;

            if (isAdjacentToOpen(ow[0], ow[1], isOpen)) {
                return ow;
            }
            if (firstClosed == null) {
                firstClosed = ow;
            }
        }
        return requireOpenable ? null : firstClosed;
    }

    /**
     * Picks the best frontier chunk in direction (dx, dz) using signed forward projection
     * so non-convex / L-shaped islands never expand on the opposite side.
     */
    public static int[] edgeCandidate(Set<String> openChunks, int centerChunkX, int centerChunkZ, int dx, int dz) {
        int[] best = null;
        long bestForward = Long.MIN_VALUE;
        long bestLateral = Long.MAX_VALUE;
        for (String key : openChunks) {
            int[] c = parseChunkKeyOrNull(key);
            if (c == null) continue;
            int nx = c[0] + dx;
            int nz = c[1] + dz;
            if (openChunks.contains(chunkKey(nx, nz))) continue;

            long relX = nx - centerChunkX;
            long relZ = nz - centerChunkZ;
            long forward = relX * dx + relZ * dz;
            long lateral = dx != 0 ? Math.abs(relZ) : Math.abs(relX);

            if (best == null
                    || forward > bestForward
                    || (forward == bestForward && lateral < bestLateral)
                    || (forward == bestForward && lateral == bestLateral && (nx < best[0] || (nx == best[0] && nz < best[1])))) {
                bestForward = forward;
                bestLateral = lateral;
                best = new int[]{nx, nz};
            }
        }
        return best;
    }
}
