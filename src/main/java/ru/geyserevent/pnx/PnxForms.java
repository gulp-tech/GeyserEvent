package ru.geyserevent.pnx;

import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.form.window.SimpleForm;
import ru.geyserevent.util.ColorUtil;

import java.util.List;

/**
 * Bedrock modal forms. FakeInventory chests often never open on PNX+AnyVersion.
 */
public final class PnxForms {

    private PnxForms() {
    }

    public static void menu(Player player, String title, String content, List<Btn> buttons) {
        if (player == null || !player.isOnline()) {
            return;
        }
        try {
            player.getTopWindow().ifPresent(player::removeWindow);
            player.forceClientCloseInventory();
            player.setFakeInventoryOpen(false);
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
        try {
            Server.getInstance().getScheduler().scheduleDelayedTask(() -> {
                if (player.isOnline()) {
                    form.send(player);
                }
            }, 1);
        } catch (Throwable ignored) {
            form.send(player);
        }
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
