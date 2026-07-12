package com.chunkbound.message;

import com.chunkbound.config.ChunkboundConfig;
import com.chunkbound.config.ConfigManager;
import com.chunkbound.quest.Quest;
import net.minecraft.advancement.Advancement;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Formatting;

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

    public void questCompleted(MinecraftServer server, int chunks) {
        if (server == null) {
            return;
        }

        String message = configManager.getConfig().messages.questCompleted.replace("{chunks}", Integer.toString(chunks));
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (configManager.getConfig().messages.showTitleOnCompletion) {
                String title = configManager.getConfig().messages.completionTitle;
                String subtitle = configManager.getConfig().messages.completionSubtitle.replace("{chunks}", Integer.toString(chunks));
                player.networkHandler.sendPacket(new TitleFadeS2CPacket(5, 25, 8));
                player.networkHandler.sendPacket(new TitleS2CPacket(format(title)));
                player.networkHandler.sendPacket(new SubtitleS2CPacket(format(subtitle)));
            }
            playSound(player, configManager.getConfig().sounds.questCompleted);
            actionBar(player, message);
        }
    }

    public void questStarted(MinecraftServer server, Quest quest) {
        if (quest == null) {
            broadcast(server, configManager.getConfig().messages.allQuestsCompleted);
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                playSound(player, configManager.getConfig().sounds.allQuestsCompleted);
            }
            return;
        }

        String message = configManager.getConfig().messages.questStarted.replace("{quest}", quest.displayName());
        broadcast(server, message);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            playSound(player, configManager.getConfig().sounds.questStarted);
        }
    }

    public void questlineCompleted(MinecraftServer server) {
        String message = configManager.getConfig().messages.questlineCompleted;
        broadcast(server, message);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            player.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 70, 20));
            player.networkHandler.sendPacket(new TitleS2CPacket(format("&6&lFree the End!")));
            player.networkHandler.sendPacket(new SubtitleS2CPacket(format("&aThe whole world is open.")));
            actionBar(player, message);
            playSound(player, configManager.getConfig().sounds.questlineCompleted);
        }
    }

    public void chunksAdded(ServerPlayerEntity player, int chunks) {
        chunksAdded(player, chunks, "");
    }

    public void chunksAdded(ServerPlayerEntity player, int chunks, String reason) {
        String message = configManager.getConfig().messages.chunksAdded
                .replace("{chunks}", Integer.toString(chunks))
                .replace("{reason}", reason == null ? "" : reason);
        send(player, message);
    }

    public void dailyStarted(MinecraftServer server) {
        broadcast(server, configManager.getConfig().messages.dailyStarted);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            playSound(player, configManager.getConfig().sounds.questStarted);
        }
    }

    public void dailyCompleted(ServerPlayerEntity player, int chunks) {
        dailyCompleted(player, chunks, "");
    }

    public void dailyCompleted(ServerPlayerEntity player, int chunks, String questName) {
        String message = configManager.getConfig().messages.dailyCompleted
                .replace("{chunks}", Integer.toString(chunks))
                .replace("{quest}", questName == null ? "" : questName);
        actionBar(player, message);
        playSound(player, configManager.getConfig().sounds.questCompleted);
    }

    public void expanded(ServerPlayerEntity player, String direction, int chunks, int pending) {
        String message = configManager.getConfig().messages.expanded
                .replace("{direction}", direction)
                .replace("{chunks}", Integer.toString(chunks))
                .replace("{pending}", Integer.toString(pending));
        send(player, message);
        actionBar(player, message);
        playSound(player, configManager.getConfig().sounds.adminAction);
    }

    public void noPendingChunks(ServerPlayerEntity player) {
        send(player, configManager.getConfig().messages.noPendingChunks);
    }

    public void chunkOpened(ServerPlayerEntity player, int chunkX, int chunkZ, int pending) {
        String message = configManager.getConfig().messages.chunkOpened
                .replace("{x}", Integer.toString(chunkX))
                .replace("{z}", Integer.toString(chunkZ))
                .replace("{pending}", Integer.toString(pending));
        send(player, message);
        actionBar(player, message);
        playSound(player, configManager.getConfig().sounds.adminAction);
    }

    public void chunkOpenFailed(ServerPlayerEntity player) {
        actionBar(player, configManager.getConfig().messages.chunkOpenFailed);
    }

    public void advancementReward(ServerPlayerEntity player, AdvancementEntry advancement, int chunks) {
        String advancementName = Advancement.getNameFromIdentity(advancement).getString();
        String message = configManager.getConfig().messages.advancementReward
                .replace("{advancement}", advancementName)
                .replace("{chunks}", Integer.toString(chunks));
        actionBar(player, message);
        playSound(player, configManager.getConfig().sounds.advancementReward);
    }

    public void welcome(ServerPlayerEntity player, Quest quest) {
        ChunkboundConfig.MessageConfig messages = configManager.getConfig().messages;
        player.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 55, 15));
        player.networkHandler.sendPacket(new TitleS2CPacket(format(messages.welcomeTitle)));
        player.networkHandler.sendPacket(new SubtitleS2CPacket(format(messages.welcomeSubtitle)));
        send(player, messages.welcomeChat);
        if (quest != null) {
            actionBar(player, formatProgress(quest, 0));
        }
        playSound(player, configManager.getConfig().sounds.welcome);
    }

    public void questProgress(ServerPlayerEntity player) {
        playSound(player, configManager.getConfig().sounds.questProgress);
    }

    public void playForSource(net.minecraft.server.command.ServerCommandSource source, String soundId) {
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            playSound(player, soundId);
        }
    }

    public String formatProgress(Quest quest, int progress) {
        if (quest == null) {
            return configManager.getConfig().messages.allQuestsCompleted;
        }

        ChunkboundConfig.MessageConfig messages = configManager.getConfig().messages;
        return messages.questProgress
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
            char character = message.charAt(i);
            if (character == '&' && i + 1 < message.length()) {
                Formatting formatting = Formatting.byCode(message.charAt(i + 1));
                if (formatting != null) {
                    appendSegment(result, segment, active);
                    if (formatting == Formatting.RESET) {
                        active.clear();
                    } else if (formatting.isColor()) {
                        active.removeIf(Formatting::isColor);
                        active.add(formatting);
                    } else if (!active.contains(formatting)) {
                        active.add(formatting);
                    }
                    i++;
                    continue;
                }
            }
            segment.append(character);
        }
        appendSegment(result, segment, active);
        return result;
    }

    private void appendSegment(MutableText result, StringBuilder segment, List<Formatting> active) {
        if (segment.length() == 0) {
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
