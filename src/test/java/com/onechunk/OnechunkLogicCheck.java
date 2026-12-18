package com.onechunk;

import com.google.gson.Gson;
import com.onechunk.progress.WorldProgress;
import com.onechunk.quest.Chapter;
import com.onechunk.quest.DefaultContent;
import com.onechunk.quest.Quest;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class OnechunkLogicCheck {
    private OnechunkLogicCheck() {
    }

    public static void main(String[] args) {
        checkChunkBoundsAndAdjacency();
        checkNetherRoundTrip();
        checkDefaultContentIntegrity();
        checkLegacyMigrationNormalization();
        System.out.println("OnechunkLogicCheck: ALL CHECKS PASSED");
    }

    private static void checkChunkBoundsAndAdjacency() {
        WorldProgress p = new WorldProgress();
        p.reset(0, -24.0, 40.0); // chunk (-2, 2)
        assertEq(p.centerChunkX, -2, "centerChunkX negative floor");
        assertEq(p.centerChunkZ, 2, "centerChunkZ positive floor");
        assertEq(p.openChunkCount(), 1, "starting radius 0 opens 1 chunk");
        assertTrue(p.isChunkOpen(-2, 2), "center chunk open");
        assertTrue(p.canOpenChunk(-1, 2), "east neighbor openable");
        assertTrue(p.canOpenChunk(-2, 1), "north neighbor openable");
        assertTrue(!p.canOpenChunk(-1, 3), "diagonal neighbor NOT openable");
        assertTrue(!p.canOpenChunk(-2, 2), "already open chunk NOT openable");

        p.openChunk(-1, 2);
        assertEq(p.unlockedChunks, 2, "unlocked count updates");
        assertTrue(p.canOpenChunk(-1, 3), "now adjacent after opening east neighbor");
        assertEq(p.minChunkX, -2, "minChunkX");
        assertEq(p.maxChunkX, -1, "maxChunkX");
    }

    private static void checkNetherRoundTrip() {
        WorldProgress p = new WorldProgress();
        p.reset(0, -136.0, 24.0); // negative and positive spawn coords
        int[] offsets = {-3, -1, 0, 1, 4};
        for (int dx : offsets) {
            for (int dz : offsets) {
                int owX = p.centerChunkX + dx;
                int owZ = p.centerChunkZ + dz;
                List<int[]> nether = p.netherChunksForOverworldChunk(owX, owZ);
                assertEq(nether.size(), 4, "2x2 nether footprint size");
                for (int[] nc : nether) {
                    int[] back = p.overworldChunkForNetherChunk(nc[0], nc[1]);
                    assertEq(back[0], owX, "nether->ow X round-trip");
                    assertEq(back[1], owZ, "nether->ow Z round-trip");
                }
            }
        }
        assertTrue(p.isNetherChunkOpen(p.netherBaseChunkX(), p.netherBaseChunkZ()), "spawn nether chunk open");
        assertTrue(!p.isNetherChunkOpen(p.netherBaseChunkX() + 2, p.netherBaseChunkZ()), "neighbor nether chunk closed");
    }

    private static void checkDefaultContentIntegrity() {
        List<Chapter> chapters = DefaultContent.defaultChapters();
        Set<String> chapterIds = new HashSet<>();
        for (Chapter ch : chapters) {
            assertTrue(chapterIds.add(ch.id), "unique chapter id: " + ch.id);
        }

        List<Quest> main = DefaultContent.defaultQuests();
        Set<String> questIds = new HashSet<>();
        for (Quest q : main) {
            assertTrue(questIds.add(q.id), "unique main quest id: " + q.id);
            assertTrue(chapterIds.contains(q.chapterId), "valid chapter for quest: " + q.id);
            assertTrue(q.amount > 0, "positive amount for quest: " + q.id);
        }

        List<Quest> daily = DefaultContent.defaultDailyQuests();
        for (Quest q : daily) {
            assertTrue(questIds.add(q.id), "unique daily quest id: " + q.id);
            assertTrue(q.amount > 0, "positive amount for daily quest: " + q.id);
        }
    }

    private static void checkLegacyMigrationNormalization() {
        String legacyJson = "{\"initialized\":true,\"centerX\":8.0,\"centerZ\":8.0,\"unlockedChunks\":1,\"pendingChunks\":-5,\"currentQuestIndex\":2}";
        WorldProgress p = new Gson().fromJson(legacyJson, WorldProgress.class);
        p.normalize();
        p.initializeChunkBoundsFromCenter();
        assertEq(p.pendingChunks, 0, "negative pendingChunks clamped");
        assertTrue(p.completedChapters != null, "completedChapters initialized");
        assertTrue(p.scoutCache != null, "scoutCache initialized");
        assertTrue(p.pinnedQuests != null, "pinnedQuests initialized");
        assertTrue(!p.dragonDefeated && !p.challengeCompleted, "dragonDefeated & challengeCompleted default false");
        assertTrue(p.isChunkOpen(0, 0), "fallback spawn chunk open");
    }

    private static void assertEq(int actual, int expected, String label) {
        if (actual != expected) {
            throw new AssertionError(label + ": expected " + expected + " but got " + actual);
        }
    }

    private static void assertTrue(boolean cond, String label) {
        if (!cond) {
            throw new AssertionError("Assertion failed: " + label);
        }
    }
}
