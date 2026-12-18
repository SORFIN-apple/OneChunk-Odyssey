package com.onechunk.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class AtomicFileUtil {
    @FunctionalInterface
    public interface PathWriter {
        void write(Path tempFile) throws IOException;
    }

    private AtomicFileUtil() {
    }

    public static Path backupPath(Path target) {
        return target.resolveSibling(target.getFileName().toString() + ".bak");
    }

    public static void writeStringAtomic(Path target, String content, boolean rotateBackup) throws IOException {
        writeWithTemp(target, tmp -> Files.writeString(tmp, content, StandardCharsets.UTF_8), rotateBackup);
    }

    public static void writeWithTemp(Path target, PathWriter writer, boolean rotateBackup) throws IOException {
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path tmp = target.resolveSibling(target.getFileName().toString() + ".tmp");
        try {
            writer.write(tmp);
            if (rotateBackup && Files.exists(target)) {
                try {
                    Files.copy(target, backupPath(target), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ignored) {
                    // Best-effort backup rotation before atomic replace
                }
            }
            moveReplace(tmp, target);
        } catch (IOException e) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
            }
            throw e;
        }
    }

    private static void moveReplace(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
