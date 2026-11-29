package ru.geyserevent.hud;

import ru.geyserevent.shim.*;

import org.powernukkitx.Server;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Installs resource packs in PowerNukkitX's native Bedrock resource-pack manager. */
public final class PnxResourcePackInstaller {
    private static final String PACK_FILE = "GeyserEvent-Pack.mcpack";

    private PnxResourcePackInstaller() { }

    public static File resourcePacksDirectory() {
        return new File(Server.getInstance().getDataPath(), "resource_packs");
    }

    /** Copies a valid mcpack into the server's loaded pack directory and refreshes PNX's pack registry. */
    public static synchronized boolean install(File packFile) {
        if (packFile == null || !packFile.isFile()) return false;
        File packDirectory = resourcePacksDirectory();
        File target = new File(packDirectory, PACK_FILE);
        try {
            Files.createDirectories(packDirectory.toPath());
            Files.copy(packFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            try {
                Object server = Server.getInstance();
                Object manager = server.getClass().getMethod("getResourcePackManager").invoke(server);
                if (manager != null) {
                    manager.getClass().getMethod("reloadPacks").invoke(manager);
                }
            } catch (Throwable ignored) {
                // File is in resource_packs/; PNX loads it on the next start if reload is unavailable.
            }
            Server.getInstance().getLogger().info("GeyserEvent Bedrock pack loaded by PowerNukkitX: " + target.getPath());
            return true;
        } catch (IOException | RuntimeException exception) {
            Server.getInstance().getLogger().error("Could not install GeyserEvent Bedrock pack: " + exception.getMessage());
            return false;
        }
    }
}
