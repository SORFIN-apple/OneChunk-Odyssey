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

    public void broadcast(MinecraftServer server, String message) {
        if (server == null || message == null || message.isBlank()) {
            return;
        }
        server.getPlayerManager().broadcast(format(message), false);
    }

    public void send(ServerPlayerEntity player, String message) {
        if (player != null && message != null && !message.isBlank()) {
            player.sendMessage(format(message), false);
        }
    }

    public void actionBar(ServerPlayerEntity player, String message) {
        if (player != null && message != null && !message.isBlank()) {
            player.sendMessage(format(message), true);
        }
    }

    public void questCompleted(MinecraftServer server, ServerPlayerEntity actor, Quest quest, int chunks) {
        if (server == null || quest == null) {
            return;
        }
        String who = actor == null ? "Team" : actor.getName().getString();
        String msg = configManager.getConfig().messages.questCompleted
                .replace("{player}", who)
                .replace("{quest}", quest.displayName())
                .replace("{chunks}", Integer.toString(chunks));
        broadcast(server, msg);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            actionBar(p, msg);
            playSound(p, configManager.getConfig().sounds.questCompleted);
        }
    }

    public void chapterCompleted(MinecraftServer server, Chapter chapter, int bonusChunks) {
        if (server == null || chapter == null) {
            return;
        }
        String msg = bonusChunks > 0
                ? configManager.getConfig().messages.chapterCompleted
                        .replace("{chapter}", chapter.displayName())
                        .replace("{chunks}", Integer.toString(bonusChunks))
                : "&6&lChapter Complete! &f" + chapter.displayName();
        String subtitle = bonusChunks > 0
                ? "&b+" + bonusChunks + " bonus chunk(s)"
                : "&aFinale complete!";
        broadcast(server, msg);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            p.networkHandler.sendPacket(new TitleFadeS2CPacket(8, 45, 12));
            p.networkHandler.sendPacket(new TitleS2CPacket(format("&6&l" + chapter.displayName())));
            p.networkHandler.sendPacket(new SubtitleS2CPacket(format(subtitle)));
            playSound(p, configManager.getConfig().sounds.chapterCompleted);
        }
    }

    public void dragonDefeated(MinecraftServer server, ServerPlayerEntity killer) {
        String who = killer == null ? "Team" : killer.getName().getString();
        String msg = configManager.getConfig().messages.dragonDefeated.replace("{player}", who);
        broadcast(server, msg);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            p.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 65, 20));
            p.networkHandler.sendPacket(new TitleS2CPacket(format("&d&lDragon Defeated!")));
            p.networkHandler.sendPacket(new SubtitleS2CPacket(format("&bWorld Core granted — your choice!")));
            playSound(p, configManager.getConfig().sounds.questlineCompleted);
        }
    }

    public void questlineCompleted(MinecraftServer server) {
        String msg = configManager.getConfig().messages.questlineCompleted;
        broadcast(server, msg);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            p.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 70, 20));
            p.networkHandler.sendPacket(new TitleS2CPacket(format("&6&lFree the End!")));
            p.networkHandler.sendPacket(new SubtitleS2CPacket(format("&aThe whole world is open.")));
            actionBar(p, msg);
            playSound(p, configManager.getConfig().sounds.questlineCompleted);
        }
    }

    public void chunksAdded(ServerPlayerEntity player, int chunks, String reason) {
        String msg = configManager.getConfig().messages.chunksAdded
                .replace("{chunks}", Integer.toString(chunks))
                .replace("{reason}", reason == null ? "" : reason);
        send(player, msg);
    }

    public void dailyStarted(MinecraftServer server) {
        broadcast(server, configManager.getConfig().messages.dailyStarted);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            playSound(p, configManager.getConfig().sounds.dailyStarted);
        }
    }

    public void dailyCompleted(MinecraftServer server, ServerPlayerEntity actor, Quest quest, int chunks) {
        if (server == null || quest == null) {
            return;
        }
        String who = actor == null ? "Team" : actor.getName().getString();
        String msg = configManager.getConfig().messages.dailyCompleted
                .replace("{player}", who)
                .replace("{quest}", quest.displayName())
                .replace("{chunks}", Integer.toString(chunks));
        broadcast(server, msg);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            actionBar(p, msg);
            playSound(p, configManager.getConfig().sounds.questCompleted);
        }
    }

    public void dailySweep(MinecraftServer server, int streak, int bonusChunks) {
        String msg = configManager.getConfig().messages.dailySweep
                .replace("{streak}", Integer.toString(streak))
                .replace("{chunks}", Integer.toString(bonusChunks));
        broadcast(server, msg);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            playSound(p, configManager.getConfig().sounds.chapterCompleted);
        }
    }

    public void expanded(ServerPlayerEntity player, String direction, int chunks, int pending) {
        String msg = configManager.getConfig().messages.expanded
                .replace("{direction}", direction)
                .replace("{chunks}", Integer.toString(chunks))
                .replace("{pending}", Integer.toString(pending));
        send(player, msg);
        actionBar(player, msg);
        playSound(player, configManager.getConfig().sounds.adminAction);
    }

    public void noPendingChunks(ServerPlayerEntity player) {
        send(player, configManager.getConfig().messages.noPendingChunks);
    }

    public void chunkOpened(ServerPlayerEntity player, int chunkX, int chunkZ, int pending) {
        String msg = configManager.getConfig().messages.chunkOpened
                .replace("{x}", Integer.toString(chunkX))
                .replace("{z}", Integer.toString(chunkZ))
                .replace("{pending}", Integer.toString(pending));
        send(player, msg);
        actionBar(player, msg);
        playSound(player, configManager.getConfig().sounds.adminAction);
    }

    public void chunkOpenFailed(ServerPlayerEntity player) {
        actionBar(player, configManager.getConfig().messages.chunkOpenFailed);
    }

    public void advancementReward(ServerPlayerEntity player, AdvancementEntry advancement, int chunks) {
        String name = Advancement.getNameFromIdentity(advancement).getString();
        String msg = configManager.getConfig().messages.advancementReward
                .replace("{advancement}", name)
                .replace("{chunks}", Integer.toString(chunks));
        actionBar(player, msg);
        playSound(player, configManager.getConfig().sounds.advancementReward);
    }

    public void welcome(ServerPlayerEntity player) {
        OnechunkConfig.MessageConfig messages = configManager.getConfig().messages;
        player.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 55, 15));
        player.networkHandler.sendPacket(new TitleS2CPacket(format(messages.welcomeTitle)));
        player.networkHandler.sendPacket(new SubtitleS2CPacket(format(messages.welcomeSubtitle)));
        send(player, messages.welcomeChat);
        player.sendMessage(quickButtonsRow(), false);
        playSound(player, configManager.getConfig().sounds.welcome);
    }

    public Text quickButtonsRow() {
        return Text.empty()
                .append(commandButton("chat.onechunk.btn.journal", "/onechunk ui 0", "chat.onechunk.btn.journal.hover", Formatting.AQUA))
                .append(Text.literal("  "))
                .append(commandButton("chat.onechunk.btn.daily", "/onechunk daily", "chat.onechunk.btn.daily.hover", Formatting.GOLD))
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

    public String formatProgress(Quest quest, int progress) {
        if (quest == null) {
            return configManager.getConfig().messages.allQuestsCompleted;
        }
        return configManager.getConfig().messages.questProgress
                .replace("{quest}", quest.displayName())
                .replace("{progress}", Integer.toString(progress))
                .replace("{amount}", Integer.toString(Math.max(1, quest.amount)));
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
        if (segment.isEmpty()) {
            return;
        }
        result.append(Text.literal(segment.toString()).formatted(active.toArray(Formatting[]::new)));
        segment.setLength(0);
    }

    private Optional<SoundEvent> soundFromId(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        try {
            Identifier identifier = Identifier.of(id);
            if (!Registries.SOUND_EVENT.containsId(identifier)) {
                return Optional.empty();
            }
            return Optional.of(Registries.SOUND_EVENT.get(identifier));
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }
}
