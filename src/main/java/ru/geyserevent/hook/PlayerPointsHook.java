package ru.geyserevent.hook;

import org.powernukkitx.Server;
import org.powernukkitx.plugin.service.RegisteredServiceProvider;
import org.powernukkitx.plugin.service.ServiceManager;
import ru.geyserevent.GeyserEventPlugin;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.UUID;

/** Integrates with the PNXPlayerPoints service, with the configured console command as fallback. */
public final class PlayerPointsHook {
    private static final String POINTS_SERVICE = "ru.voidpe.points.PointsService";

    private final GeyserEventPlugin plugin;
    private Object pointsService;
    private Method addMethod;
    private Method balanceMethod;

    public PlayerPointsHook(GeyserEventPlugin plugin) {
        this.plugin = plugin;
        setupHook();
    }

    public void setupHook() {
        pointsService = null;
        addMethod = null;
        balanceMethod = null;
        try {
            Server server = Server.getInstance();
            ServiceManager manager = server == null ? null : server.getServiceManager();
            if (manager == null) {
                plugin.getLogger().warning("PNXPlayerPoints service manager is missing; using the configured fallback command.");
                return;
            }
            Class<?> contract = findPointsContract(manager);
            if (contract == null) {
                plugin.getLogger().warning("PNXPlayerPoints service is not registered; using the configured fallback command.");
                return;
            }
            @SuppressWarnings({"rawtypes", "unchecked"})
            RegisteredServiceProvider<?> registration = manager.getProvider((Class) contract);
            if (registration == null || registration.getProvider() == null) {
                plugin.getLogger().warning("PNXPlayerPoints service provider is unavailable; using the configured fallback command.");
                return;
            }
            pointsService = registration.getProvider();
            addMethod = findMethod(pointsService.getClass(), "add", UUID.class, long.class);
            if (addMethod == null) {
                addMethod = findMethod(pointsService.getClass(), "add", UUID.class, int.class);
            }
            balanceMethod = findMethod(pointsService.getClass(), "balance", UUID.class);
            if (balanceMethod == null) {
                balanceMethod = findMethod(pointsService.getClass(), "look", UUID.class);
            }
            if (addMethod == null) {
                plugin.getLogger().warning("PNXPlayerPoints add() is missing; using the configured fallback command.");
                pointsService = null;
                return;
            }
            plugin.getLogger().info("Connected to the native PNXPlayerPoints service.");
        } catch (Throwable exception) {
            pointsService = null;
            addMethod = null;
            balanceMethod = null;
            plugin.getLogger().warning("PNXPlayerPoints is unavailable; using the configured fallback command: " + exception.getMessage());
        }
    }

    private static Class<?> findPointsContract(ServiceManager manager) {
        Collection<Class<?>> known = manager.getKnownService();
        if (known == null) {
            return null;
        }
        for (Class<?> service : known) {
            if (service != null && POINTS_SERVICE.equals(service.getName())) {
                return service;
            }
        }
        return null;
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... params) {
        Class<?> cursor = type;
        while (cursor != null) {
            try {
                Method method = cursor.getDeclaredMethod(name, params);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                cursor = cursor.getSuperclass();
            }
        }
        for (Class<?> iface : type.getInterfaces()) {
            Method method = findMethod(iface, name, params);
            if (method != null) {
                return method;
            }
        }
        return null;
    }

    public boolean giveShards(UUID playerUuid, String playerName, int amount) {
        if (amount <= 0) {
            return false;
        }
        if (plugin.getPluginConfig().isUsePlayerPointsApi() && playerUuid != null) {
            if (pointsService == null) {
                setupHook();
            }
            if (pointsService != null && addMethod != null) {
                try {
                    Object result = addMethod.getParameterCount() == 2 && addMethod.getParameterTypes()[1] == int.class
                            ? addMethod.invoke(pointsService, playerUuid, amount)
                            : addMethod.invoke(pointsService, playerUuid, (long) amount);
                    if (!Boolean.FALSE.equals(result)) {
                        return true;
                    }
                } catch (Throwable exception) {
                    plugin.getLogger().warning("PNXPlayerPoints add operation failed: " + exception.getMessage());
                }
            }
        }

        String template = plugin.getPluginConfig().getFallbackCommand();
        if (template == null || template.isBlank() || playerName == null || playerName.isBlank()) {
            return false;
        }
        String command = template.replace("%player%", playerName).replace("%amount%", Integer.toString(amount)).trim();
        if (command.startsWith("/")) {
            command = command.substring(1);
        }
        if (command.isBlank()) {
            return false;
        }
        try {
            Server.getInstance().executeCommand(Server.getInstance().getConsoleSender(), command);
            return true;
        } catch (Exception exception) {
            plugin.getLogger().warning("Fallback points command failed: " + exception.getMessage());
            return false;
        }
    }

    public int lookShards(UUID playerUuid) {
        if (playerUuid == null || pointsService == null || balanceMethod == null) {
            return 0;
        }
        try {
            Object value = balanceMethod.invoke(pointsService, playerUuid);
            return value instanceof Number number ? (int) Math.max(0, Math.min(Integer.MAX_VALUE, number.longValue())) : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }
}
