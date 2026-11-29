package ru.geyserevent.pnx;

import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.form.window.SimpleForm;
import org.powernukkitx.plugin.Plugin;
import ru.geyserevent.util.ColorUtil;

import java.util.List;

/**
 * Bedrock modal forms. Chest GUIs on this PNX build never show items.
 */
public final class PnxForms {

    private PnxForms() {
    }

    public static void menu(Player player, String title, String content, List<Btn> buttons) {
        if (player == null || !player.isOnline()) {
            return;
        }
        try {
            player.closeFormWindows();
        } catch (Throwable ignored) {
        }
        try {
            player.getTopWindow().ifPresent(top -> {
                try {
                    player.removeWindow(top);
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
        SimpleForm form = new SimpleForm(plain(title), plain(content));
        if (buttons != null) {
            for (Btn button : buttons) {
                if (button == null) {
                    continue;
                }
                form.addButton(plain(button.text), clicker -> {
                    if (button.action != null) {
                        try {
                            button.action.run();
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
        }
        Runnable send = () -> {
            if (!player.isOnline()) {
                return;
            }
            try {
                player.sendForm(form);
            } catch (Throwable ignored) {
                try {
                    form.send(player);
                } catch (Throwable ignored2) {
                }
            }
        };
        Plugin plugin = null;
        try {
            plugin = Server.getInstance().getPluginManager().getPlugin("GeyserEvent");
        } catch (Throwable ignored) {
        }
        if (plugin != null) {
            try {
                Server.getInstance().getScheduler().scheduleDelayedTask(plugin, send, 1);
                return;
            } catch (Throwable ignored) {
            }
        }
        send.run();
    }

    public static Btn btn(String text, Runnable action) {
        return new Btn(text, action);
    }

    public static String plain(String text) {
        return ColorUtil.color(text == null ? "" : text);
    }

    public record Btn(String text, Runnable action) {
    }
}
