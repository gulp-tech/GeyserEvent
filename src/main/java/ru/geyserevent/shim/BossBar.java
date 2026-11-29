package ru.geyserevent.shim;

import org.powernukkitx.Player;
import ru.geyserevent.pnx.Pnx;

/** Shared dummy boss bar wrapping PNX DummyBossBar. */
public final class BossBar {

    private final Pnx.SharedBar bar;

    public BossBar(String title) {
        this.bar = new Pnx.SharedBar(title == null ? "" : title);
    }

    public void setTitle(String title) {
        bar.setTitle(title);
    }

    public void setProgress(double progress) {
        bar.setProgress(progress);
    }

    public void addPlayer(Player player) {
        bar.addPlayer(player);
    }

    public void removePlayer(Player player) {
        bar.removePlayer(player);
    }

    public void removeAll() {
        bar.removeAll();
    }

    public void setVisible(boolean visible) {
        if (!visible) {
            bar.removeAll();
        }
    }

    public boolean isVisible() {
        return true;
    }

    public void setColor(BarColor color) {
    }

    public java.util.Collection<Player> getPlayers() {
        return java.util.List.of();
    }
}

