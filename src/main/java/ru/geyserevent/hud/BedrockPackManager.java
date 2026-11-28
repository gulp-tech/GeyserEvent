package ru.geyserevent.hud;

import ru.geyserevent.shim.*;

import ru.geyserevent.GeyserEventPlugin;

import java.io.File;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Installs and reloads the event resource pack through PowerNukkitX's Bedrock pack manager. */
public final class BedrockPackManager {
    private static final String PACK_NAME = "GeyserEvent-Pack.mcpack";

    private final GeyserEventPlugin plugin;
    private String installResult = "ещё не выполнялась";

    public BedrockPackManager(GeyserEventPlugin plugin) {
        this.plugin = plugin;
        exportAndInstallResourcePack();
    }

    public void exportAndInstallResourcePack() {
        File exported = getExportedPackFile();
        File parent = exported.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            installResult = "не удалось создать каталог экспорта " + parent.getPath();
            return;
        }
        if (!plugin.saveResource("resourcepack/" + PACK_NAME, true) || !exported.isFile()) {
            installResult = "встроенный ресурс " + PACK_NAME + " отсутствует";
            plugin.getLogger().warning("Bedrock resource pack is missing from the plugin jar: " + PACK_NAME);
            return;
        }
        if (!plugin.getPluginConfig().isAutoInstallResourcePackToPnx()) {
            installResult = "автоустановка отключена; ресурс экспортирован в " + exported.getPath();
            return;
        }
        if (!PnxResourcePackInstaller.install(exported)) {
            installResult = "PowerNukkitX не смог загрузить " + exported.getPath();
            plugin.getLogger().error(installResult);
            return;
        }
        installResult = "зарегистрирован PowerNukkitX: " + getInstalledPackFile().getPath();
        logPackManifest(exported);
    }

    private void logPackManifest(File file) {
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry manifest = zip.getEntry("manifest.json");
            if (manifest == null) {
                plugin.getLogger().warning("Bedrock pack has no manifest.json: " + file.getPath());
                return;
            }
            plugin.getLogger().info("Loaded Bedrock resource pack " + file.getName()
                    + " (" + file.length() + " bytes)");
        } catch (Exception exception) {
            plugin.getLogger().warning("Could not inspect Bedrock resource pack: " + exception.getMessage());
        }
    }

    public File getInstalledPackFile() {
        return new File(PnxResourcePackInstaller.resourcePacksDirectory(), PACK_NAME);
    }

    public List<String> getNativePackDirectories() {
        return List.of(PnxResourcePackInstaller.resourcePacksDirectory().getPath());
    }

    public String getPackInstallResult() {
        return installResult;
    }

    public File getExportedPackFile() {
        return new File(new File(plugin.getDataFolder(), "resourcepack"), PACK_NAME);
    }
}
