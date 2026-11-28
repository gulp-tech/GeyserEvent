package ru.geyserevent.shim;

import org.powernukkitx.block.Block;
import ru.geyserevent.pnx.Pnx;

/** Snapshot of a block id for schematic restore. */
public final class BlockData implements Cloneable {

    private final String id;

    public BlockData(String id) {
        this.id = id == null ? Pnx.AIR : id;
    }

    public static BlockData of(Block block) {
        return new BlockData(block == null ? Pnx.AIR : block.getId());
    }

    public static BlockData create(String id) {
        return new BlockData(Pnx.id(id));
    }

    public String getId() {
        return id;
    }

    public String getAsString() {
        return id;
    }

    public void apply(org.powernukkitx.block.Block block) {
        Pnx.setType(block, id);
    }

    public void apply(org.powernukkitx.level.Location location) {
        Pnx.setBlock(location, id);
    }

    @Override
    public BlockData clone() {
        return new BlockData(id);
    }
}
