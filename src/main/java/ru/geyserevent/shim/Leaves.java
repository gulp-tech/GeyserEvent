package ru.geyserevent.shim;

/** Bukkit block-data stand-in; leaf persistence is ignored on Bedrock. */
public final class Leaves extends BlockData {

    public Leaves() {
        super("minecraft:oak_leaves");
    }

    public void setPersistent(boolean persistent) {
    }
}
