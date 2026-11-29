package ru.geyserevent.command;

import ru.geyserevent.shim.*;

import org.powernukkitx.command.Command;
import org.powernukkitx.command.CommandExecutor;
import org.powernukkitx.command.CommandSender;
import org.powernukkitx.Player;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.util.ColorUtil;

import java.util.Collections;
import java.util.List;

public final class GiftCommand implements CommandExecutor {

    private final GeyserEventPlugin plugin;

    public GiftCommand(GeyserEventPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ColorUtil.color("&e┠ &cТолько для игроков."));
            return true;
        }
        if (!player.hasPermission("geyserevent.use")) {
            return true;
        }
        if (!plugin.getBedrockService().canParticipate(player)) {
            player.sendMessage(plugin.getPluginConfig().getMsgOnlyBedrock());
            return true;
        }
        if (plugin.getNewYearEventManager() == null) {
            return true;
        }
        plugin.getNewYearEventManager().openExchangeMenu(player);
        return true;
    }


}
