package com.onechunk;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.onechunk.config.ConfigManager;
import com.onechunk.config.OnechunkConfig;
import com.onechunk.network.OdysseyNetworking;
import com.onechunk.network.OdysseySnapshot;
import com.onechunk.progress.ChunkScout;
import com.onechunk.progress.WorldProgress;
import com.onechunk.quest.Chapter;
import com.onechunk.quest.DefaultContent;
import com.onechunk.quest.Quest;
import com.onechunk.quest.QuestManager;
import com.onechunk.util.ChunkMath;

import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class OnechunkLogicCheck {
    private static final Pattern FORMAT_SPEC = Pattern.compile("%[sd]");

    private OnechunkLogicCheck() {
    }

    public static void main(String[] args) throws Exception {
        checkChunkBoundsAndAdjacency();
        checkNetherRoundTrip();
        checkEdgeCandidateNonConvex();
        checkDefaultContentIntegrity();
        checkLegacyMigrationNormalization();
        checkConfigNormalizeSafety();
        checkCompactSnapshotSizeAt1000Chunks();
        checkLangParityAndTagNormalization();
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
        p.reset(0, -136.0, 24.0);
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

    private static void checkEdgeCandidateNonConvex() {
        // L-shaped island stretched west and south from (0,0); expanding east must NEVER pick (-1, 1)
        Set<String> open = new HashSet<>(Set.of("-3,0", "-2,0", "-1,0", "0,0", "0,1", "0,2", "1,0"));
        int[] east = ChunkMath.edgeCandidate(open, 0, 0, 1, 0);
        assertTrue(east != null && east[0] == 2 && east[1] == 0, "east expands to (2,0), got " + Arrays.toString(east));

        int[] west = ChunkMath.edgeCandidate(open, 0, 0, -1, 0);
        assertTrue(west != null && west[0] == -4 && west[1] == 0, "west expands to (-4,0), got " + Arrays.toString(west));

        int[] south = ChunkMath.edgeCandidate(open, 0, 0, 0, 1);
        assertTrue(south != null && south[0] == 0 && south[1] == 3, "south expands to (0,3), got " + Arrays.toString(south));

        int[] north = ChunkMath.edgeCandidate(open, 0, 0, 0, -1);
        assertTrue(north != null && north[0] == 0 && north[1] == -1, "north expands to (0,-1), got " + Arrays.toString(north));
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
            assertNoHashTag(q);
        }

        List<Quest> daily = DefaultContent.defaultDailyQuests();
        for (Quest q : daily) {
            assertTrue(questIds.add(q.id), "unique daily quest id: " + q.id);
            assertTrue(q.amount > 0, "positive amount for daily quest: " + q.id);
            assertNoHashTag(q);
        }
    }

    private static void assertNoHashTag(Quest q) {
        if (q.itemTag != null) assertTrue(!q.itemTag.startsWith("#"), "no leading # in itemTag: " + q.id);
        if (q.blockTag != null) assertTrue(!q.blockTag.startsWith("#"), "no leading # in blockTag: " + q.id);
        if (q.biomeTag != null) assertTrue(!q.biomeTag.startsWith("#"), "no leading # in biomeTag: " + q.id);
    }

    private static void checkLegacyMigrationNormalization() {
        String legacyJson = "{\"initialized\":true,\"centerX\":8.0,\"centerZ\":8.0,\"minChunkX\":-1,\"maxChunkX\":1,\"minChunkZ\":0,\"maxChunkZ\":1,\"pendingChunks\":-5,\"openChunks\":[\"bad_key\",\"0,0\"]}";
        WorldProgress p = new Gson().fromJson(legacyJson, WorldProgress.class);
        p.normalize();
        assertEq(p.openChunkCount(), 1, "bad_key stripped on normalize");
        assertEq(p.pendingChunks, 0, "negative pendingChunks clamped");
        assertTrue(p.completedChapters != null, "completedChapters initialized");
        assertTrue(p.scoutCache != null, "scoutCache initialized");
        assertTrue(p.pinnedQuests != null, "pinnedQuests initialized");
        assertTrue(!p.dragonDefeated && !p.challengeCompleted, "flags default false");

        // Legacy 1.0 save with empty openChunks and valid rectangular bounds must preserve all chunks
        String rectLegacy = "{\"initialized\":true,\"centerX\":8.0,\"centerZ\":8.0,\"minChunkX\":-1,\"maxChunkX\":1,\"minChunkZ\":0,\"maxChunkZ\":1}";
        WorldProgress p2 = new Gson().fromJson(rectLegacy, WorldProgress.class);
        p2.normalize();
        p2.initializeChunkBoundsFromCenter();
        assertEq(p2.openChunkCount(), 6, "legacy 3x2 rectangle preserved");
        assertTrue(p2.isChunkOpen(-1, 0) && p2.isChunkOpen(1, 1), "legacy corners preserved");

        // ChunkScout surface/deep helper semantics
        ChunkScout s = ChunkScout.legacyFromFlags("minecraft:plains", 64, false, true, false);
        assertTrue(!s.hasSurfaceLava && s.hasDeepLava && s.isLegacyOrPlaceholder(), "legacy lava flagged honestly");
    }

    private static void checkConfigNormalizeSafety() {
        OnechunkConfig cfg = new OnechunkConfig();
        cfg.voidChunkMode = false;
        cfg.chapters = new ArrayList<>(cfg.chapters);
        cfg.chapters.add(null);
        cfg.quests = new ArrayList<>(cfg.quests);
        cfg.quests.remove(0); // simulate admin deleting a default quest
        cfg.quests.add(null);
        cfg.daily.quests = new ArrayList<>(cfg.daily.quests);
        Quest bad = new Quest();
        bad.id = "custom_zero";
        bad.amount = 0;
        cfg.daily.quests.add(bad);
        cfg.daily.quests.add(null);

        int expectedQuests = cfg.quests.size() - 1;
        boolean changed = ConfigManager.normalize(cfg);
        assertTrue(changed, "normalize detects mutations");
        assertTrue(!cfg.voidChunkMode, "voidChunkMode=false must be respected");
        assertEq(cfg.quests.size(), expectedQuests, "admin-deleted default quest must NOT be resurrected");
        assertEq(bad.amount, 1, "daily quest amount clamped to 1");
        assertTrue(!ConfigManager.normalize(cfg), "second normalize is a clean no-op");
    }

    private static void checkCompactSnapshotSizeAt1000Chunks() {
        OdysseySnapshot snap = new OdysseySnapshot();
        snap.biomePalette = List.of("minecraft:plains", "minecraft:forest", "minecraft:desert", "minecraft:ocean");
        snap.chapters = new ArrayList<>();
        for (Chapter ch : DefaultContent.defaultChapters()) {
            OdysseySnapshot.ChapterEntry ce = new OdysseySnapshot.ChapterEntry();
            ce.id = ch.id;
            ce.title = ch.title;
            ce.titleKey = ch.titleKey;
            ce.iconItem = ch.iconItem;
            snap.chapters.add(ce);
        }
        for (Quest q : DefaultContent.defaultQuests()) {
            OdysseySnapshot.QuestEntry qe = new OdysseySnapshot.QuestEntry();
            qe.id = q.id;
            qe.chapterId = q.chapterId;
            qe.title = q.title;
            qe.titleKey = q.resolvedTitleKey();
            qe.iconItem = q.resolvedIconItem();
            qe.amount = q.amount;
            snap.mainQuests.add(qe);
        }
        // 1000 open corridor chunks + 2002 frontier neighbors = 3002 entries (with packed exact scout pos)
        for (int i = 0; i < 1000; i++) {
            snap.chunks.add(new int[]{i, 0, i % 4, 64, OdysseySnapshot.FLAG_OPEN, Integer.MIN_VALUE, 0x888888});
            snap.chunks.add(new int[]{i, 1, i % 4, 64, OdysseySnapshot.FLAG_SURFACE_LAVA, 62, 0x885588});
            snap.chunks.add(new int[]{i, -1, i % 4, 64, OdysseySnapshot.FLAG_DEEP_LAVA, -54, 0x884488});
        }
        String json = new Gson().toJson(snap);
        assertTrue(json.length() < OdysseyNetworking.MAX_JSON_LENGTH,
                "3000 compact chunks must fit MAX_JSON_LENGTH, got " + json.length());
    }

    private static void checkLangParityAndTagNormalization() throws Exception {
        assertEqStr(QuestManager.normalizeResourceId("#minecraft:is_nether"), "minecraft:is_nether", "strip # prefix");
        assertEqStr(QuestManager.normalizeResourceId("minecraft:logs"), "minecraft:logs", "plain id unchanged");

        Path enPath = Path.of("src/main/resources/assets/onechunk/lang/en_us.json");
        Path ruPath = Path.of("src/main/resources/assets/onechunk/lang/ru_ru.json");
        if (!Files.exists(enPath) || !Files.exists(ruPath)) {
            return;
        }
        Gson gson = new Gson();
        Type mapType = new TypeToken<Map<String, String>>() {}.getType();
        Map<String, String> en;
        Map<String, String> ru;
        try (Reader er = Files.newBufferedReader(enPath); Reader rr = Files.newBufferedReader(ruPath)) {
            en = gson.fromJson(er, mapType);
            ru = gson.fromJson(rr, mapType);
        }
        assertTrue(en.keySet().equals(ru.keySet()), "en_us and ru_ru must have identical keys");
        for (String key : en.keySet()) {
            assertEqStr(extractSpecs(en.get(key)), extractSpecs(ru.get(key)), "format spec parity for " + key);
        }
        for (Quest q : DefaultContent.defaultQuests()) {
            assertTrue(en.containsKey(q.resolvedTitleKey()), "missing lang key for main quest: " + q.id);
        }
        for (Quest q : DefaultContent.defaultDailyQuests()) {
            assertTrue(en.containsKey(q.resolvedTitleKey()), "missing lang key for daily quest: " + q.id);
        }
    }

    private static String extractSpecs(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        Matcher m = FORMAT_SPEC.matcher(s);
        while (m.find()) {
            sb.append(m.group());
        }
        return sb.toString();
    }

    private static void assertEq(int actual, int expected, String label) {
        if (actual != expected) {
            throw new AssertionError(label + ": expected " + expected + " but got " + actual);
        }
    }

    private static void assertEqStr(String actual, String expected, String label) {
        if (!expected.equals(actual)) {
            throw new AssertionError(label + ": expected '" + expected + "' but got '" + actual + "'");
        }
    }

    private static void assertTrue(boolean cond, String label) {
        if (!cond) {
            throw new AssertionError("Assertion failed: " + label);
        }
    }
}
