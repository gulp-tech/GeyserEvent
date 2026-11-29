package ru.geyserevent.shim;

import org.powernukkitx.block.Block;
import ru.geyserevent.pnx.Pnx;

/** Snapshot of a block id for schematic restore. */
public final class BlockData implements Cloneable {

    private final String id;

    public BlockData(String id) {
        this.id = id == null || id.isBlank() ? Pnx.AIR : id;
    }

    public static BlockData of(Block block) {
        if (block == null) {
            return new BlockData(Pnx.AIR);
        }
        try {
            return new BlockData(block.getBlockState().toString());
        } catch (Throwable ignored) {
            return new BlockData(block.getId());
        }
    }

    public static BlockData create(String id) {
        return new BlockData(id);
    }

    public String getId() {
        return Pnx.id(id);
    }

    public String getAsString() {
        return id;
    }

    public void apply(org.powernukkitx.block.Block block) {
        Pnx.place(block, id);
    }

    public void apply(org.powernukkitx.level.Location location) {
        if (location == null || location.getLevel() == null) {
            return;
        }
        Pnx.place(location.getLevel(), location.getFloorX(), location.getFloorY(), location.getFloorZ(), id);
    }

    @Override
    public BlockData clone() {
        return new BlockData(id);
    }
}
