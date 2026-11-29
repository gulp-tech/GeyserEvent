package ru.geyserevent.pnx;

import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerEnumName;
import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.packet.ContainerOpenPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventoryContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventorySlotPacket;
import org.powernukkitx.Player;
import org.powernukkitx.inventory.fake.FakeInventory;
import org.powernukkitx.inventory.fake.FakeInventoryType;
import org.powernukkitx.item.Item;
import org.powernukkitx.math.Vector3;

import java.lang.reflect.Field;
import java.util.Map;

/**
 * ChestMenu-style fake chest: open immediately (no NetworkStackLatency wait)
 * and send contents with FullContainerName so Bedrock actually draws items.
 */
public final class GuiFakeInventory extends FakeInventory {

    public GuiFakeInventory(FakeInventoryType type, String title, int size) {
        super(type, title, size);
        remapSlots();
    }

    private void remapSlots() {
        try {
            Map<Integer, ContainerEnumName> map = slotTypeMap();
            map.clear();
            for (int i = 0; i < getSize(); i++) {
                map.put(i, ContainerEnumName.INVENTORY_CONTAINER);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public Map<Integer, ContainerEnumName> slotTypeMap() {
        Map<Integer, ContainerEnumName> map = super.slotTypeMap();
        for (int i = 0; i < getSize(); i++) {
            map.put(i, ContainerEnumName.INVENTORY_CONTAINER);
        }
        return map;
    }

    @Override
    public void onOpen(Player player) {
        try {
            player.setFakeInventoryOpen(true);
        } catch (Throwable ignored) {
        }
        Object fakeBlock = thisFakeBlock();
        if (fakeBlock != null) {
            try {
                fakeBlock.getClass().getMethod("create", Player.class, String.class)
                        .invoke(fakeBlock, player, getTitle());
            } catch (Throwable ignored) {
                try {
                    fakeBlock.getClass().getMethod("create", Player.class).invoke(fakeBlock, player);
                } catch (Throwable ignored2) {
                }
            }
        }
        Vector3 pos = firstPos(fakeBlock, player);
        int x;
        int y;
        int z;
        if (pos != null) {
            x = pos.getFloorX();
            y = pos.getFloorY();
            z = pos.getFloorZ();
        } else {
            x = player.getFloorX();
            y = player.getFloorY() + 2;
            z = player.getFloorZ();
        }
        try {
            viewers.add(player);
        } catch (Throwable ignored) {
        }
        try {
            ContainerOpenPacket packet = new ContainerOpenPacket();
            packet.setContainerID((byte) player.getWindowId(this));
            packet.setContainerType(getType());
            packet.setPosition(Vector3i.from(x, y, z));
            player.sendPacket(packet);
        } catch (Throwable ignored) {
        }
        sendContents(player);
    }

    @Override
    public void sendContents(Player player) {
        sendContents(new Player[]{player});
    }

    @Override
    public void sendContents(Player... players) {
        InventoryContentPacket packet = new InventoryContentPacket();
        int size = getSize();
        for (int i = 0; i < size; i++) {
            Item item = getUnclonedItem(i);
            packet.getSlots().add(item == null ? Item.AIR.toNetwork() : item.toNetwork());
        }
        for (Player player : players) {
            int id = player.getWindowId(this);
            if (id == -1 || !player.spawned) {
                close(player);
                continue;
            }
            packet.setContainerId(id);
            packet.setFullContainerName(new FullContainerName(ContainerEnumName.INVENTORY_CONTAINER, null));
            player.sendPacket(packet);
        }
    }

    @Override
    public void sendSlot(int index, Player... players) {
        InventorySlotPacket packet = new InventorySlotPacket();
        packet.setSlot(index);
        Item item = getUnclonedItem(index);
        packet.setItem(item == null ? Item.AIR.toNetwork() : item.toNetwork());
        for (Player player : players) {
            int id = player.getWindowId(this);
            if (id == -1) {
                close(player);
                continue;
            }
            packet.setContainerID(id);
            packet.setFullContainerName(new FullContainerName(ContainerEnumName.INVENTORY_CONTAINER, null));
            player.sendPacket(packet);
        }
    }

    private Object thisFakeBlock() {
        Class<?> type = FakeInventory.class;
        while (type != null) {
            try {
                Field field = type.getDeclaredField("fakeBlock");
                field.setAccessible(true);
                return field.get(this);
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    private Vector3 firstPos(Object fakeBlock, Player player) {
        Object block = fakeBlock != null ? fakeBlock : thisFakeBlock();
        if (block == null) {
            return null;
        }
        try {
            Object set = block.getClass().getMethod("getLastPositions", Player.class).invoke(block, player);
            if (set instanceof Iterable<?> iterable) {
                for (Object entry : iterable) {
                    if (entry instanceof Vector3 vector) {
                        return vector;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
