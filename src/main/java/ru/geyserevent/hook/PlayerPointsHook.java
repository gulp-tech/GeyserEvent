package ru.geyserevent.hook;

import ru.geyserevent.shim.*;

import org.powernukkitx.Server;
import org.powernukkitx.plugin.service.RegisteredServiceProvider;
import ru.geyserevent.GeyserEventPlugin;

import java.lang.reflect.Method;
import java.util.UUID;

/** Integrates with the PNXPlayerPoints service, with the configured console command as fallback. */
public final class PlayerPointsHook {
    private final GeyserEventPlugin plugin;
    private Object pointsService;
    private Method addMethod;
    private Method balanceMethod;

    public PlayerPointsHook(GeyserEventPlugin plugin) {
        this.plugin = plugin;
        setupHook();
    }

    public void setupHook() {
        try {
            Class<?> contract = Server.getInstance().getServiceManager().getKnownService().stream()
                    .filter(service -> service.getName().equals("ru.voidpe.points.PointsService"))
                    .findFirst().orElse(null);
            if (contract == null) {
                pointsService = null;
                addMethod = null;
                balanceMethod = null;
                plugin.getLogger().warning("PNXPlayerPoints service is not registered; using the configured fallback command.");
                return;
            }
            RegisteredServiceProvider<?> registration = findRegistration(contract);
            if (registration == null) {
                pointsService = null;
                addMethod = null;
                balanceMethod = null;
                plugin.getLogger().warning("PNXPlayerPoints service provider is unavailable; using the configured fallback command.");
                return;
            }
            pointsService = registration.getProvider();
            addMethod = pointsService.getClass().getMethod("add", UUID.class, long.class);
            balanceMethod = pointsService.getClass().getMethod("balance", UUID.class);
            plugin.getLogger().info("Connected to the native PNXPlayerPoints service.");
        } catch (ReflectiveOperationException | LinkageError exception) {
            pointsService = null;
            addMethod = null;
            balanceMethod = null;
            plugin.getLogger().warning("PNXPlayerPoints is unavailable; using the configured fallback command: " + exception.getMessage());
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private RegisteredServiceProvider<?> findRegistration(Class<?> contract) {
        return Server.getInstance().getServiceManager().getProvider((Class) contract);
    }

    public boolean giveShards(UUID playerUuid, String playerName, int amount) {
        if (amount <= 0) return false;
        if (plugin.getPluginConfig().isUsePlayerPointsApi() && playerUuid != null) {
            if (pointsService == null) setupHook();
            if (pointsService != null && addMethod != null) {
                try {
                    if (Boolean.TRUE.equals(addMethod.invoke(pointsService, playerUuid, (long) amount))) return true;
                } catch (ReflectiveOperationException | RuntimeException exception) {
                    plugin.getLogger().warning("PNXPlayerPoints add operation failed: " + exception.getMessage());
                }
            }
        }

        String template = plugin.getPluginConfig().getFallbackCommand();
        if (template == null || template.isBlank() || playerName == null || playerName.isBlank()) return false;
        String command = template.replace("%player%", playerName).replace("%amount%", Integer.toString(amount)).trim();
        if (command.startsWith("/")) command = command.substring(1);
        if (command.isBlank()) return false;
        try {
            Server.getInstance().executeCommand(Server.getInstance().getConsoleSender(), command);
            return true;
        } catch (Exception exception) {
            plugin.getLogger().warning("Fallback points command failed: " + exception.getMessage());
            return false;
        }
    }

    public int lookShards(UUID playerUuid) {
        if (playerUuid == null || pointsService == null || balanceMethod == null) return 0;
        try {
            Object value = balanceMethod.invoke(pointsService, playerUuid);
            return value instanceof Number number ? (int) Math.max(0, Math.min(Integer.MAX_VALUE, number.longValue())) : 0;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return 0;
        }
    }
}
