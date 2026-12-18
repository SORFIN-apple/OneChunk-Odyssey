package com.onechunk.message;

import com.onechunk.config.ConfigManager;
import com.onechunk.config.OnechunkConfig;
import com.onechunk.quest.Chapter;
import com.onechunk.quest.Quest;
import net.minecraft.advancement.Advancement;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class MessageManager {
    private final ConfigManager configManager;

    public MessageManager(ConfigManager configManager) {
        this.configManager = configManager;
    }

    public void broadcast(MinecraftServer server, Text message) {
        if (server == null || message == null) return;
        server.getPlayerManager().broadcast(message, false);
    }

    public void broadcast(MinecraftServer server, String message) {
        if (server == null || message == null || message.isBlank()) return;
        server.getPlayerManager().broadcast(format(message), false);
    }

    public void send(ServerPlayerEntity player, Text message) {
        if (player != null && message != null) {
            player.sendMessage(message, false);
        }
    }

    public void send(ServerPlayerEntity player, String message) {
        if (player != null && message != null && !message.isBlank()) {
            player.sendMessage(format(message), false);
        }
    }

    public void actionBar(ServerPlayerEntity player, Text message) {
        if (player != null && message != null) {
            player.sendMessage(message, true);
        }
    }

    public void actionBar(ServerPlayerEntity player, String message) {
        if (player != null && message != null && !message.isBlank()) {
            player.sendMessage(format(message), true);
        }
    }

    private Text actorName(ServerPlayerEntity actor) {
        return actor == null ? Text.translatable("msg.onechunk.team") : actor.getName();
    }

    private Text questName(Quest quest) {
        String key = quest.resolvedTitleKey();
        if (key != null && !key.isBlank()) {
            return Text.translatableWithFallback(key, quest.displayName());
        }
        return Text.literal(quest.displayName());
    }

    private Text chapterName(Chapter chapter) {
        if (chapter.titleKey != null && !chapter.titleKey.isBlank()) {
            return Text.translatableWithFallback(chapter.titleKey, chapter.displayName());
        }
        return Text.literal(chapter.displayName());
    }

    public void questCompleted(MinecraftServer server, ServerPlayerEntity actor, Quest quest, int chunks) {
        if (server == null || quest == null) return;
        String override = configManager.getConfig().messages.questCompleted;
        Text msg = hasOverride(override)
                ? format(override
                        .replace("{player}", actor == null ? "Team" : actor.getName().getString())
                        .replace("{quest}", quest.displayName())
                        .replace("{chunks}", Integer.toString(chunks)))
                : Text.translatable("msg.onechunk.quest_completed", actorName(actor), questName(quest), chunks);
        broadcast(server, msg);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            actionBar(p, msg);
            playSound(p, configManager.getConfig().sounds.questCompleted);
        }
    }

    public void chapterCompleted(MinecraftServer server, Chapter chapter, int bonusChunks, boolean finaleDragonFollows) {
        if (server == null || chapter == null) return;
        String override = configManager.getConfig().messages.chapterCompleted;
        Text msg;
        if (bonusChunks > 0 && hasOverride(override)) {
            msg = format(override
                    .replace("{chapter}", chapter.displayName())
                    .replace("{chunks}", Integer.toString(bonusChunks)));
        } else if (bonusChunks > 0) {
            msg = Text.translatable("msg.onechunk.chapter_completed_bonus", chapterName(chapter), bonusChunks);
        } else {
            msg = Text.translatable("msg.onechunk.chapter_completed", chapterName(chapter));
        }
        broadcast(server, msg);

        Text subtitle = bonusChunks > 0
                ? Text.translatable("msg.onechunk.chapter_subtitle_bonus", bonusChunks).formatted(Formatting.AQUA)
                : Text.translatable("msg.onechunk.chapter_subtitle_done").formatted(Formatting.GREEN);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (!finaleDragonFollows) {
                p.networkHandler.sendPacket(new TitleFadeS2CPacket(8, 45, 12));
                p.networkHandler.sendPacket(new TitleS2CPacket(chapterName(chapter).copy().formatted(Formatting.GOLD, Formatting.BOLD)));
                p.networkHandler.sendPacket(new SubtitleS2CPacket(subtitle));
            }
            playSound(p, configManager.getConfig().sounds.chapterCompleted);
        }
    }

    public void dragonDefeated(MinecraftServer server, ServerPlayerEntity killer) {
        String override = configManager.getConfig().messages.dragonDefeated;
        Text msg = hasOverride(override)
                ? format(override.replace("{player}", killer == null ? "Team" : killer.getName().getString()))
                : Text.translatable("msg.onechunk.dragon_defeated", actorName(killer));
        broadcast(server, msg);
        Text title = Text.translatable("msg.onechunk.dragon_title").formatted(Formatting.LIGHT_PURPLE, Formatting.BOLD);
        Text subtitle = Text.translatable("msg.onechunk.dragon_subtitle").formatted(Formatting.AQUA);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            p.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 65, 20));
            p.networkHandler.sendPacket(new TitleS2CPacket(title));
            p.networkHandler.sendPacket(new SubtitleS2CPacket(subtitle));
            playSound(p, configManager.getConfig().sounds.questlineCompleted);
        }
    }

    public void questlineCompleted(MinecraftServer server) {
        String override = configManager.getConfig().messages.questlineCompleted;
        Text msg = hasOverride(override)
                ? format(override)
                : Text.translatable("msg.onechunk.world_unbound");
        broadcast(server, msg);
        Text title = Text.translatable("msg.onechunk.unbound_title").formatted(Formatting.GOLD, Formatting.BOLD);
        Text subtitle = Text.translatable("msg.onechunk.unbound_subtitle").formatted(Formatting.GREEN);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            p.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 70, 20));
            p.networkHandler.sendPacket(new TitleS2CPacket(title));
            p.networkHandler.sendPacket(new SubtitleS2CPacket(subtitle));
            actionBar(p, msg);
            playSound(p, configManager.getConfig().sounds.questlineCompleted);
        }
    }

    public void chunksAdded(ServerPlayerEntity player, int chunks, Text reason) {
        String override = configManager.getConfig().messages.chunksAdded;
        if (hasOverride(override)) {
            send(player, override
                    .replace("{chunks}", Integer.toString(chunks))
                    .replace("{reason}", reason == null ? "" : reason.getString()));
        } else {
            send(player, Text.translatable("msg.onechunk.chunks_added", chunks, reason == null ? Text.empty() : reason));
        }
    }

    public void dailyStarted(MinecraftServer server) {
        String override = configManager.getConfig().messages.dailyStarted;
        Text msg = hasOverride(override)
                ? format(override)
                : Text.translatable("msg.onechunk.daily_started");
        broadcast(server, msg);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            playSound(p, configManager.getConfig().sounds.dailyStarted);
        }
    }

    public void dailyCompleted(MinecraftServer server, ServerPlayerEntity actor, Quest quest, int chunks) {
        if (server == null || quest == null) return;
        String override = configManager.getConfig().messages.dailyCompleted;
        Text msg = hasOverride(override)
                ? format(override
                        .replace("{player}", actor == null ? "Team" : actor.getName().getString())
                        .replace("{quest}", quest.displayName())
                        .replace("{chunks}", Integer.toString(chunks)))
                : Text.translatable("msg.onechunk.daily_completed", actorName(actor), questName(quest), chunks);
        broadcast(server, msg);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            actionBar(p, msg);
            playSound(p, configManager.getConfig().sounds.questCompleted);
        }
    }

    public void dailySweep(MinecraftServer server, int streak, int bonusChunks) {
        String override = configManager.getConfig().messages.dailySweep;
        Text msg = hasOverride(override)
                ? format(override
                        .replace("{streak}", Integer.toString(streak))
                        .replace("{chunks}", Integer.toString(bonusChunks)))
                : Text.translatable("msg.onechunk.daily_sweep", streak, bonusChunks);
        broadcast(server, msg);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            playSound(p, configManager.getConfig().sounds.chapterCompleted);
        }
    }

    public void expanded(ServerPlayerEntity player, String direction, int chunks, int pending) {
        String override = configManager.getConfig().messages.expanded;
        Text dirText = Text.translatableWithFallback("dir.onechunk." + direction, direction);
        Text msg = hasOverride(override)
                ? format(override
                        .replace("{direction}", direction)
                        .replace("{chunks}", Integer.toString(chunks))
                        .replace("{pending}", Integer.toString(pending)))
                : Text.translatable("msg.onechunk.expanded", dirText, chunks, pending);
        send(player, msg);
        actionBar(player, msg);
        playSound(player, configManager.getConfig().sounds.adminAction);
    }

    public void noPendingChunks(ServerPlayerEntity player) {
        String override = configManager.getConfig().messages.noPendingChunks;
        Text msg = hasOverride(override)
                ? format(override)
                : Text.translatable("msg.onechunk.no_pending_chunks");
        send(player, msg);
        actionBar(player, msg);
    }

    public void chunkOpened(ServerPlayerEntity player, int chunkX, int chunkZ, int pending) {
        String override = configManager.getConfig().messages.chunkOpened;
        Text msg = hasOverride(override)
                ? format(override
                        .replace("{x}", Integer.toString(chunkX))
                        .replace("{z}", Integer.toString(chunkZ))
                        .replace("{pending}", Integer.toString(pending)))
                : Text.translatable("msg.onechunk.chunk_opened", chunkX, chunkZ, pending);
        send(player, msg);
        actionBar(player, msg);
        playSound(player, configManager.getConfig().sounds.adminAction);
    }

    public void chunkOpenFailed(ServerPlayerEntity player) {
        String override = configManager.getConfig().messages.chunkOpenFailed;
        Text msg = hasOverride(override)
                ? format(override)
                : Text.translatable("msg.onechunk.chunk_open_failed");
        actionBar(player, msg);
    }

    public void chunkOpenDimensionBlocked(ServerPlayerEntity player) {
        actionBar(player, Text.translatable("msg.onechunk.expand_wrong_dimension").formatted(Formatting.RED));
    }

    public void advancementReward(ServerPlayerEntity player, AdvancementEntry advancement, int chunks) {
        Text name = Advancement.getNameFromIdentity(advancement);
        String override = configManager.getConfig().messages.advancementReward;
        Text msg = hasOverride(override)
                ? format(override
                        .replace("{advancement}", name.getString())
                        .replace("{chunks}", Integer.toString(chunks)))
                : Text.translatable("msg.onechunk.advancement_reward", name, chunks);
        actionBar(player, msg);
        playSound(player, configManager.getConfig().sounds.advancementReward);
    }

    public void welcome(ServerPlayerEntity player) {
        OnechunkConfig.MessageConfig messages = configManager.getConfig().messages;
        Text title = hasOverride(messages.welcomeTitle)
                ? format(messages.welcomeTitle)
                : Text.translatable("msg.onechunk.welcome_title").formatted(Formatting.AQUA, Formatting.BOLD);
        Text subtitle = hasOverride(messages.welcomeSubtitle)
                ? format(messages.welcomeSubtitle)
                : Text.translatable("msg.onechunk.welcome_subtitle").formatted(Formatting.GRAY);
        Text chat = hasOverride(messages.welcomeChat)
                ? format(messages.welcomeChat)
                : Text.translatable("msg.onechunk.welcome_chat");
        player.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 55, 15));
        player.networkHandler.sendPacket(new TitleS2CPacket(title));
        player.networkHandler.sendPacket(new SubtitleS2CPacket(subtitle));
        send(player, chat);
        player.sendMessage(quickButtonsRow(), false);
        playSound(player, configManager.getConfig().sounds.welcome);
    }

    public Text quickButtonsRow() {
        return Text.empty()
                .append(commandButton("chat.onechunk.btn.journal", "/onechunk ui 0", "chat.onechunk.btn.journal.hover", Formatting.AQUA))
                .append(Text.literal("  "))
                .append(commandButton("chat.onechunk.btn.daily", "/onechunk ui 1", "chat.onechunk.btn.daily.hover", Formatting.GOLD))
                .append(Text.literal("  "))
                .append(commandButton("chat.onechunk.btn.map", "/onechunk ui 2", "chat.onechunk.btn.map.hover", Formatting.GREEN));
    }

    public Text commandButton(String labelKey, String command, String hoverKey, Formatting color) {
        return Text.translatable(labelKey)
                .formatted(color, Formatting.BOLD)
                .styled(style -> style
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.translatable(hoverKey))));
    }

    public void questProgress(ServerPlayerEntity player) {
        playSound(player, configManager.getConfig().sounds.questProgress);
    }

    public void playForSource(ServerCommandSource source, String soundId) {
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            playSound(player, soundId);
        }
    }

    public Text formatProgress(Quest quest, int progress) {
        if (quest == null) {
            String override = configManager.getConfig().messages.allQuestsCompleted;
            return hasOverride(override) ? format(override) : Text.translatable("msg.onechunk.all_quests_completed");
        }
        String override = configManager.getConfig().messages.questProgress;
        int amount = Math.max(1, quest.amount);
        if (hasOverride(override)) {
            return format(override
                    .replace("{quest}", quest.displayName())
                    .replace("{progress}", Integer.toString(progress))
                    .replace("{amount}", Integer.toString(amount)));
        }
        return Text.translatable("msg.onechunk.quest_progress", questName(quest), progress, amount);
    }

    private boolean hasOverride(String value) {
        return value != null && !value.isBlank();
    }

    private void playSound(ServerPlayerEntity player, String soundId) {
        if (!configManager.getConfig().sounds.enabled) {
            return;
        }
        soundFromId(soundId).ifPresent(sound -> player.playSound(
                sound,
                configManager.getConfig().sounds.volume,
                configManager.getConfig().sounds.pitch
        ));
    }

    public Text format(String message) {
        MutableText result = Text.empty();
        StringBuilder segment = new StringBuilder();
        List<Formatting> active = new ArrayList<>();

        for (int i = 0; i < message.length(); i++) {
            char c = message.charAt(i);
            if (c == '&' && i + 1 < message.length()) {
                Formatting f = Formatting.byCode(message.charAt(i + 1));
                if (f != null) {
                    appendSegment(result, segment, active);
                    if (f == Formatting.RESET) {
                        active.clear();
                    } else if (f.isColor()) {
                        active.removeIf(Formatting::isColor);
                        active.add(f);
                    } else if (!active.contains(f)) {
                        active.add(f);
                    }
                    i++;
                    continue;
                }
            }
            segment.append(c);
        }
        appendSegment(result, segment, active);
        return result;
    }

    private void appendSegment(MutableText result, StringBuilder segment, List<Formatting> active) {
        if (segment.isEmpty()) return;
        result.append(Text.literal(segment.toString()).formatted(active.toArray(Formatting[]::new)));
        segment.setLength(0);
    }

    private Optional<SoundEvent> soundFromId(String id) {
        if (id == null || id.isBlank()) return Optional.empty();
        try {
            Identifier identifier = Identifier.of(id);
            if (!Registries.SOUND_EVENT.containsId(identifier)) return Optional.empty();
            return Optional.of(Registries.SOUND_EVENT.get(identifier));
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }
}
