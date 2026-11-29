package ru.geyserevent.command;

import ru.geyserevent.shim.*;

import org.powernukkitx.command.Command;
import org.powernukkitx.command.CommandExecutor;
import org.powernukkitx.command.CommandSender;
import org.powernukkitx.Player;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.event.EventType;
import ru.geyserevent.ronaldo.RonaldoEventManager;
import ru.geyserevent.util.ColorUtil;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public final class RonaldoCommand implements CommandExecutor {

    private final GeyserEventPlugin plugin;

    public RonaldoCommand(GeyserEventPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("geyserevent.admin")) {
            sender.sendMessage(ColorUtil.color("&e┠ &cНет прав. Нужно &#E0C912geyserevent.admin&c."));
            return true;
        }
        String sub = args.length == 0 ? "start" : args[0].toLowerCase(Locale.ROOT);
        RonaldoEventManager mgr = plugin.getRonaldoEventManager();
        if (sub.equals("stop") || sub.equals("off") || sub.equals("стоп")) {
            if (mgr == null || !mgr.isActive()) {
                sender.sendMessage(ColorUtil.color("&e┠ &cРоналду сейчас не активен."));
                return true;
            }
            mgr.stopEvent();
            sender.sendMessage(ColorUtil.color("&e┠ &#34D711Стадион убран, варп удалён."));
            return true;
        }
        sender.sendMessage(ColorUtil.color("&e┠ &cРоналду SIUU временно выключен в коде."));
        return true;
    }


}
