package com.onechunk.client;

import com.onechunk.item.ModItems;
import com.onechunk.network.OdysseySnapshot;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ClientState {
    private static OdysseySnapshot snapshot = new OdysseySnapshot();
    private static long lastSyncMs;
    private static boolean hasSnapshot;
    private static boolean hudVisible = true;

    private static final Set<Long> openChunkKeys = new HashSet<>();
    private static final Map<Long, OdysseySnapshot.ChunkEntry> frontierMap = new HashMap<>();
    private static final Map<Long, OdysseySnapshot.ChunkEntry> openMap = new HashMap<>();
    private static final Map<String, ItemStack> iconCache = new HashMap<>();

    private ClientState() {
    }

    public static void applySnapshot(OdysseySnapshot incoming) {
        if (incoming == null) return;
        snapshot = incoming;
        lastSyncMs = System.currentTimeMillis();
        hasSnapshot = true;

        openChunkKeys.clear();
        openMap.clear();
        frontierMap.clear();
        if (incoming.openChunks != null) {
            for (OdysseySnapshot.ChunkEntry e : incoming.openChunks) {
                long k = pack(e.x, e.z);
                openChunkKeys.add(k);
                openMap.put(k, e);
            }
        }
        if (incoming.frontierChunks != null) {
            for (OdysseySnapshot.ChunkEntry e : incoming.frontierChunks) {
                frontierMap.put(pack(e.x, e.z), e);
            }
        }
    }

    public static void clear() {
        snapshot = new OdysseySnapshot();
        hasSnapshot = false;
        openChunkKeys.clear();
        openMap.clear();
        frontierMap.clear();
    }

    public static OdysseySnapshot get() {
        return snapshot;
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
        return openChunkKeys.contains(pack(x, z));
    }

    public static boolean isAdjacentToOpen(int x, int z) {
        return isOpen(x + 1, z) || isOpen(x - 1, z) || isOpen(x, z + 1) || isOpen(x, z - 1);
    }

    public static OdysseySnapshot.ChunkEntry chunkInfo(int x, int z) {
        long k = pack(x, z);
        OdysseySnapshot.ChunkEntry open = openMap.get(k);
        return open != null ? open : frontierMap.get(k);
    }

    public static int[] overworldChunkForNether(int netherX, int netherZ) {
        int owX = snapshot.centerChunkX + Math.floorDiv(netherX - snapshot.netherBaseChunkX, 2);
        int owZ = snapshot.centerChunkZ + Math.floorDiv(netherZ - snapshot.netherBaseChunkZ, 2);
        return new int[]{owX, owZ};
    }

    public static int[] netherStartForOverworld(int owX, int owZ) {
        int nx = snapshot.netherBaseChunkX + (owX - snapshot.centerChunkX) * 2;
        int nz = snapshot.netherBaseChunkZ + (owZ - snapshot.centerChunkZ) * 2;
        return new int[]{nx, nz};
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
        if (biomeId == null) return 0xFF475569;
        String id = biomeId.toLowerCase();
        if (id.contains("ocean") || id.contains("river")) return 0xFF2563EB;
        if (id.contains("desert") || id.contains("beach")) return 0xFFD4A359;
        if (id.contains("badlands")) return 0xFFC25E32;
        if (id.contains("snow") || id.contains("ice") || id.contains("frozen") || id.contains("peaks")) return 0xFFCBD5E1;
        if (id.contains("jungle")) return 0xFF15803D;
        if (id.contains("cherry")) return 0xFFEC4899;
        if (id.contains("dark_forest") || id.contains("taiga")) return 0xFF166534;
        if (id.contains("forest") || id.contains("grove")) return 0xFF22A053;
        if (id.contains("swamp") || id.contains("mangrove")) return 0xFF4D7C0F;
        if (id.contains("savanna")) return 0xFF9C9A3E;
        if (id.contains("mushroom")) return 0xFF9333EA;
        if (id.contains("mountain") || id.contains("stony") || id.contains("windswept")) return 0xFF64748B;
        if (id.contains("nether") || id.contains("crimson")) return 0xFFDC2626;
        if (id.contains("warped")) return 0xFF0D9488;
        if (id.contains("soul")) return 0xFF57534E;
        if (id.contains("basalt")) return 0xFF3F3F46;
        if (id.contains("end")) return 0xFFA855F7;
        return 0xFF4D9C59; // plains/meadow default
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

    private static long pack(int x, int z) {
        return (((long) x) << 32) ^ (z & 0xFFFFFFFFL);
    }
}
