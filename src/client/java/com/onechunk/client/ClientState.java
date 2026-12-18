package com.onechunk.client;

import com.onechunk.item.ModItems;
import com.onechunk.network.OdysseySnapshot;
import com.onechunk.util.ChunkMath;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ClientState {
    private static OdysseySnapshot snapshot = new OdysseySnapshot();
    private static long lastSyncMs;
    private static boolean hasSnapshot;
    private static boolean hudVisible = true;

    private static final Map<Long, OdysseySnapshot.ChunkEntry> openMap = new HashMap<>();
    private static final Map<Long, OdysseySnapshot.ChunkEntry> frontierMap = new HashMap<>();
    private static final List<OdysseySnapshot.ChunkEntry> openList = new ArrayList<>();
    private static final List<OdysseySnapshot.ChunkEntry> frontierList = new ArrayList<>();
    private static final Set<Long> newlyOpenedChunks = new HashSet<>();
    private static final Map<String, ItemStack> iconCache = new HashMap<>();

    private ClientState() {
    }

    public static void applySnapshot(OdysseySnapshot incoming) {
        if (incoming == null) return;
        incoming.normalize();

        Set<Long> prevOpen = hasSnapshot ? new HashSet<>(openMap.keySet()) : null;
        snapshot = incoming;
        lastSyncMs = System.currentTimeMillis();
        hasSnapshot = true;

        openMap.clear();
        frontierMap.clear();
        openList.clear();
        frontierList.clear();

        List<String> palette = incoming.biomePalette;
        for (int[] row : incoming.chunks) {
            if (row == null || row.length < 5) continue;
            OdysseySnapshot.ChunkEntry e = new OdysseySnapshot.ChunkEntry();
            e.x = row[0];
            e.z = row[1];
            int biomeIdx = row[2];
            e.biomeId = (biomeIdx >= 0 && biomeIdx < palette.size()) ? palette.get(biomeIdx) : "";
            e.surfaceY = row[3];
            int flags = row[4];
            e.open = (flags & OdysseySnapshot.FLAG_OPEN) != 0;
            e.hasSurfaceWater = (flags & OdysseySnapshot.FLAG_SURFACE_WATER) != 0;
            e.hasDeepWater = (flags & OdysseySnapshot.FLAG_DEEP_WATER) != 0;
            e.hasSurfaceLava = (flags & OdysseySnapshot.FLAG_SURFACE_LAVA) != 0;
            e.hasDeepLava = (flags & OdysseySnapshot.FLAG_DEEP_LAVA) != 0;
            e.hasBlockEntity = (flags & OdysseySnapshot.FLAG_CONTAINER) != 0;
            e.hasLootContainer = (flags & OdysseySnapshot.FLAG_LOOT_CONTAINER) != 0;
            e.legacyScout = (flags & OdysseySnapshot.FLAG_LEGACY_SCOUT) != 0;
            e.unscouted = (flags & OdysseySnapshot.FLAG_UNSCOUTED) != 0;
            e.lavaY = row.length >= 6 ? row[5] : Integer.MIN_VALUE;
            if (row.length >= 7) {
                int packed = row[6];
                e.waterPos = (packed >>> 16) & 0xFF;
                e.lavaPos = (packed >>> 8) & 0xFF;
                e.lootPos = packed & 0xFF;
            }

            long k = ChunkMath.pack(e.x, e.z);
            if (e.open) {
                openMap.put(k, e);
                openList.add(e);
                if (prevOpen != null && !prevOpen.contains(k)) {
                    newlyOpenedChunks.add(k);
                }
            } else {
                frontierMap.put(k, e);
                frontierList.add(e);
            }
        }
    }

    public static List<Long> consumeNewlyOpenedChunks() {
        if (newlyOpenedChunks.isEmpty()) return List.of();
        List<Long> out = new ArrayList<>(newlyOpenedChunks);
        newlyOpenedChunks.clear();
        return out;
    }

    public static void clear() {
        snapshot = new OdysseySnapshot();
        hasSnapshot = false;
        lastSyncMs = 0L;
        openMap.clear();
        frontierMap.clear();
        openList.clear();
        frontierList.clear();
        newlyOpenedChunks.clear();
        iconCache.clear();
    }

    public static OdysseySnapshot get() {
        return snapshot;
    }

    public static List<OdysseySnapshot.ChunkEntry> openChunks() {
        return openList;
    }

    public static List<OdysseySnapshot.ChunkEntry> frontierChunks() {
        return frontierList;
    }

    public static boolean hasSnapshot() {
        return hasSnapshot;
    }

    public static boolean isHudVisible() {
        return hudVisible;
    }

    public static void toggleHud() {
        hudVisible = !hudVisible;
    }

    public static boolean isOpen(int x, int z) {
        return openMap.containsKey(ChunkMath.pack(x, z));
    }

    public static boolean isAdjacentToOpen(int x, int z) {
        return ChunkMath.isAdjacentToOpen(x, z, ClientState::isOpen);
    }

    public static OdysseySnapshot.ChunkEntry chunkInfo(int x, int z) {
        long k = ChunkMath.pack(x, z);
        OdysseySnapshot.ChunkEntry open = openMap.get(k);
        return open != null ? open : frontierMap.get(k);
    }

    public static int[] overworldChunkForNether(int netherX, int netherZ) {
        return ChunkMath.overworldChunkForNether(netherX, netherZ,
                snapshot.centerChunkX, snapshot.centerChunkZ, snapshot.netherBaseChunkX, snapshot.netherBaseChunkZ);
    }

    public static int[] netherStartForOverworld(int owX, int owZ) {
        return ChunkMath.netherStartForOverworld(owX, owZ,
                snapshot.centerChunkX, snapshot.centerChunkZ, snapshot.netherBaseChunkX, snapshot.netherBaseChunkZ);
    }

    public static boolean isPinned(String questId) {
        return snapshot.pinnedQuestIds != null && snapshot.pinnedQuestIds.contains(questId);
    }

    public static List<OdysseySnapshot.QuestEntry> trackedQuests() {
        List<OdysseySnapshot.QuestEntry> result = new ArrayList<>();
        if (snapshot.pinnedQuestIds != null && !snapshot.pinnedQuestIds.isEmpty()) {
            for (String id : snapshot.pinnedQuestIds) {
                OdysseySnapshot.QuestEntry q = findQuest(id);
                if (q != null) result.add(q);
            }
        }
        if (result.isEmpty() && snapshot.mainQuests != null) {
            for (OdysseySnapshot.QuestEntry q : snapshot.mainQuests) {
                if (!q.completed) {
                    result.add(q);
                    break;
                }
            }
        }
        return result;
    }

    private static OdysseySnapshot.QuestEntry findQuest(String id) {
        if (snapshot.mainQuests != null) {
            for (OdysseySnapshot.QuestEntry q : snapshot.mainQuests) {
                if (id.equals(q.id)) return q;
            }
        }
        if (snapshot.dailyQuests != null) {
            for (OdysseySnapshot.QuestEntry q : snapshot.dailyQuests) {
                if (id.equals(q.id)) return q;
            }
        }
        return null;
    }

    public static int dailyDoneCount() {
        if (snapshot.dailyQuests == null) return 0;
        int count = 0;
        for (OdysseySnapshot.QuestEntry q : snapshot.dailyQuests) {
            if (q.completed) count++;
        }
        return count;
    }

    public static long remainingDaySeconds() {
        long elapsedTicks = Math.max(0L, (System.currentTimeMillis() - lastSyncMs) / 50L);
        long ticksLeft = Math.max(0L, snapshot.ticksUntilNextDay - elapsedTicks);
        return ticksLeft / 20L;
    }

    public static String formatCountdown() {
        long totalSec = remainingDaySeconds();
        long min = totalSec / 60L;
        long sec = totalSec % 60L;
        return String.format("%02d:%02d", min, sec);
    }

    public static String chapterTitle(OdysseySnapshot.ChapterEntry ch) {
        if (ch == null) return "";
        if (ch.titleKey != null && I18n.hasTranslation(ch.titleKey)) {
            return I18n.translate(ch.titleKey);
        }
        return ch.title == null ? ch.id : ch.title;
    }

    public static String questTitle(OdysseySnapshot.QuestEntry q) {
        if (q == null) return "";
        if (q.titleKey != null && I18n.hasTranslation(q.titleKey)) {
            return I18n.translate(q.titleKey);
        }
        return q.title == null ? q.id : q.title;
    }

    public static String biomeLabel(String biomeId) {
        if (biomeId == null || biomeId.isBlank()) return I18n.translate("ui.onechunk.unknown_biome");
        String key = "biome." + biomeId.replace(':', '.');
        if (I18n.hasTranslation(key)) {
            return I18n.translate(key);
        }
        int colon = biomeId.indexOf(':');
        String raw = colon >= 0 ? biomeId.substring(colon + 1) : biomeId;
        String[] parts = raw.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    public static int biomeColor(String biomeId) {
        if (biomeId == null || biomeId.isBlank()) return 0xFF475569;
        String id = biomeId.toLowerCase(Locale.ROOT);
        if (id.contains("ocean") || id.contains("river")) return 0xFF2563EB;
        if (id.contains("desert") || id.contains("beach")) return 0xFFD4A359;
        if (id.contains("badlands")) return 0xFFC25E32;
        if (id.contains("stony") || id.contains("mountain") || id.contains("windswept")) return 0xFF64748B;
        if (id.contains("snow") || id.contains("ice") || id.contains("frozen") || id.contains("peaks")) return 0xFFCBD5E1;
        if (id.contains("jungle")) return 0xFF15803D;
        if (id.contains("cherry")) return 0xFFEC4899;
        if (id.contains("dark_forest") || id.contains("taiga")) return 0xFF166534;
        if (id.contains("forest") || id.contains("grove")) return 0xFF22A053;
        if (id.contains("swamp") || id.contains("mangrove")) return 0xFF4D7C0F;
        if (id.contains("savanna")) return 0xFF9C9A3E;
        if (id.contains("mushroom")) return 0xFF9333EA;
        if (id.contains("nether") || id.contains("crimson")) return 0xFFDC2626;
        if (id.contains("warped")) return 0xFF0D9488;
        if (id.contains("soul")) return 0xFF57534E;
        if (id.contains("basalt")) return 0xFF3F3F46;
        if (id.contains("end")) return 0xFFA855F7;
        return 0xFF4D9C59;
    }

    /**
     * Applies subtle terrain elevation shading around sea level (Y=63) so the map shows real relief.
     */
    public static int shadeByHeight(int argb, int surfaceY) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        int delta = Math.max(-28, Math.min(34, (surfaceY - 63) / 2 * 3));
        r = Math.max(0, Math.min(255, r + delta));
        g = Math.max(0, Math.min(255, g + delta));
        b = Math.max(0, Math.min(255, b + delta));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static ItemStack resolveIcon(String itemId) {
        String key = itemId == null || itemId.isBlank() ? "onechunk:chunk_expander" : itemId;
        return iconCache.computeIfAbsent(key, id -> {
            Identifier parsed = Identifier.tryParse(id);
            if (parsed != null && Registries.ITEM.containsId(parsed)) {
                Item item = Registries.ITEM.get(parsed);
                if (item != null) return new ItemStack(item);
            }
            return new ItemStack(ModItems.CHUNK_EXPANDER);
        });
    }
}
