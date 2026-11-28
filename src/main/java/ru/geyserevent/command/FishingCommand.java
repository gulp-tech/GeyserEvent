package ru.geyserevent.command;

import ru.geyserevent.shim.*;

import org.powernukkitx.command.Command;
import org.powernukkitx.command.CommandExecutor;
import org.powernukkitx.command.CommandSender;
import org.powernukkitx.Player;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.event.EventType;
import ru.geyserevent.fishing.FishingEventManager;
import ru.geyserevent.util.ColorUtil;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public final class FishingCommand implements CommandExecutor {

    private final GeyserEventPlugin plugin;

    public FishingCommand(GeyserEventPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("geyserevent.admin")) {
            sender.sendMessage(ColorUtil.color("&e┠ &cНет прав. Нужно &#E0C912geyserevent.admin&c."));
            return true;
        }
        String sub = args.length == 0 ? "start" : args[0].toLowerCase(Locale.ROOT);
        FishingEventManager mgr = plugin.getFishingEventManager();
        if (mgr == null) {
            sender.sendMessage(ColorUtil.color("&e┠ &cМенеджер рыбалки не загружен."));
            return true;
        }
        switch (sub) {
            case "here", "тут", "здесь" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(ColorUtil.color("&e┠ &cТолько для игроков: &#E0C912/" + label + " here"));
                    return true;
                }
                boolean started = plugin.getRiftManager().startEventAt(player.getLocation(), EventType.FISHING);
                sender.sendMessage(started
                        ? ColorUtil.color("&e┠ &#34D711Рыбалка запущена здесь. Координаты в чат.")
                        : ColorUtil.color("&e┠ &cНе удалось запустить."));
                return true;
            }
            case "stop", "off", "стоп" -> {
                if (!mgr.isActive()) {
                    sender.sendMessage(ColorUtil.color("&e┠ &cРыбалка сейчас не активна."));
                    return true;
                }
                mgr.stopEvent();
                sender.sendMessage(ColorUtil.color("&e┠ &#34D711Пруд убран."));
                return true;
            }
            case "help", "?" -> {
                sender.sendMessage(ColorUtil.color("&e┼ &b&lРыбалка"));
                sender.sendMessage(ColorUtil.color("&e┠ &#E0C912/" + label + " &8— &fзапустить в мире ивентов"));
                sender.sendMessage(ColorUtil.color("&e┠ &#E0C912/" + label + " here &8— &fна своей позиции"));
                sender.sendMessage(ColorUtil.color("&e┠ &#E0C912/" + label + " stop &8— &fстоп"));
                sender.sendMessage(ColorUtil.color("&e┠ &#E0C912/rift menu &8— &fлут удочек"));
                sender.sendMessage(ColorUtil.color("&e┠ &#E0C912/rift copylot excavation fishing"));
                return true;
            }
            default -> {
                boolean started = plugin.getRiftManager().startEventRandomInConfiguredWorld(EventType.FISHING);
                sender.sendMessage(started
                        ? ColorUtil.color("&e┠ &#34D711Рыбалка запущена. Координаты в чат, &#E0C912/event gps")
                        : ColorUtil.color("&e┠ &cНе удалось запустить в мире ивентов."));
                return true;
            }
        }
    }


}
