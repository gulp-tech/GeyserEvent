package ru.geyserevent.pnx;

import org.powernukkitx.inventory.fake.FakeInventory;
import org.powernukkitx.inventory.fake.FakeInventoryType;
import org.powernukkitx.item.Item;

/**
 * Remembers menu items even if PNX FakeInventory storage is empty when we copy
 * them into a world chest. Does not send Bedrock packets itself.
 */
public final class GuiFakeInventory extends FakeInventory {

    private final Item[] stored;

    public GuiFakeInventory(FakeInventoryType type, String title, int size) {
        super(type, title, size);
        this.stored = new Item[getSize()];
        for (int i = 0; i < stored.length; i++) {
            stored[i] = Item.AIR;
        }
    }

    @Override
    public boolean setItem(int index, Item item, boolean send) {
        if (index >= 0 && index < stored.length) {
            stored[index] = item == null || item.isNull() ? Item.AIR : item.clone();
        }
        return super.setItem(index, item, send);
    }

    public Item storedItem(int index) {
        if (index < 0 || index >= stored.length) {
            return Item.AIR;
        }
        Item item = stored[index];
        return item == null ? Item.AIR : item;
    }

    public int storedSize() {
        return stored.length;
    }
}
