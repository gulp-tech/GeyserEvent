package ru.geyserevent.pnx;

import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerEnumName;
import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.packet.InventoryContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventorySlotPacket;
import org.powernukkitx.Player;
import org.powernukkitx.inventory.fake.FakeInventory;
import org.powernukkitx.inventory.fake.FakeInventoryType;
import org.powernukkitx.item.Item;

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
}
