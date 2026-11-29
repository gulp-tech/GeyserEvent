package ru.geyserevent.hook;

import ru.geyserevent.shim.*;

import org.powernukkitx.level.Level;
import org.powernukkitx.level.Location;

/**
 * WorldGuard is a Java/Bukkit plugin and is not available on PowerNukkitX.
 * Protection of event zones is handled by {@code RiftEventListener} instead.
 */
public final class WorldGuardHook {

    public static final String REGION_ID = "geyserevent_mine";
    public static final String EVENT_REGION_ID = "geyserevent_event";
    public static final String ALIEN_REGION_ID = "geyserevent_alien";

    public WorldGuardHook() {
    }

    public boolean isAvailable() {
        return false;
    }

    public boolean syncMineRegion(Level world, int centerX, int centerY, int centerZ,
                                  int radiusX, int radiusY, int radiusZ) {
        return false;
    }

    public boolean ensureMineRegion(Level world, int centerX, int centerY, int centerZ,
                                    int radiusX, int radiusY, int radiusZ) {
        return false;
    }

    public boolean removeMineRegion(Level world) {
        return false;
    }

    public boolean removeRegion(Level world, String regionId) {
        return false;
    }

    public boolean syncProtectionRegion(Level world, String regionId, int centerX, int centerY, int centerZ, int radius) {
        return false;
    }

    /** {@code true} — взрывы не запрещены внешним регион-плагином. */
    public boolean allowsExplosion(Location loc) {
        return true;
    }
}
