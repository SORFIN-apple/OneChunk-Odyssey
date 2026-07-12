package com.chunkbound.permission;

import net.minecraft.server.command.ServerCommandSource;

import java.lang.reflect.Method;

public final class PermissionUtil {
    private static Method permissionsCheck;
    private static boolean lookedUp;

    private PermissionUtil() {
    }

    public static boolean has(ServerCommandSource source, String permission, int fallbackLevel) {
        Boolean externalResult = checkExternal(source, permission, fallbackLevel);
        if (externalResult != null) {
            return externalResult;
        }
        return source.hasPermissionLevel(fallbackLevel);
    }

    private static Boolean checkExternal(ServerCommandSource source, String permission, int fallbackLevel) {
        try {
            if (!lookedUp) {
                lookedUp = true;
                Class<?> permissionsClass = Class.forName("me.lucko.fabric.api.permissions.v0.Permissions");
                permissionsCheck = permissionsClass.getMethod("check", ServerCommandSource.class, String.class, int.class);
            }
            if (permissionsCheck != null) {
                return (Boolean) permissionsCheck.invoke(null, source, permission, fallbackLevel);
            }
        } catch (ClassNotFoundException ignored) {
            permissionsCheck = null;
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }
}
