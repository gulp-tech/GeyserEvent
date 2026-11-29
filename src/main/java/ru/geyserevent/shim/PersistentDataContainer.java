package ru.geyserevent.shim;

import org.powernukkitx.entity.Entity;
import org.powernukkitx.item.Item;
import org.powernukkitx.nbt.tag.CompoundTag;
import ru.geyserevent.pnx.Pnx;

/** NBT-backed stand-in for Bukkit PersistentDataContainer. */
public final class PersistentDataContainer {

    private final Item item;
    private final Entity entity;

    private PersistentDataContainer(Item item, Entity entity) {
        this.item = item;
        this.entity = entity;
    }

    public static PersistentDataContainer ofItem(Item item) {
        return new PersistentDataContainer(item, null);
    }

    public static PersistentDataContainer ofEntity(Entity entity) {
        return new PersistentDataContainer(null, entity);
    }

    /** Bukkit code passed ItemMeta here; NBT lives on the item. */
    public static PersistentDataContainer ofEntity(ItemMeta meta) {
        return ofItem(meta == null ? null : meta.getItem());
    }

    public <T> T getOrDefault(NamespacedKey key, PersistentDataType<T> type, T def) {
        T value = get(key, type);
        return value != null ? value : def;
    }

    private CompoundTag nbt(boolean create) {
        if (item != null) {
            if (Pnx.isAir(item)) {
                return null;
            }
            return create ? item.getOrCreateNbt() : item.getNbt();
        }
        if (entity != null) {
            return entity.getNbt();
        }
        return null;
    }

    public boolean has(NamespacedKey key, PersistentDataType<?> type) {
        CompoundTag nbt = nbt(false);
        return nbt != null && key != null && nbt.contains(key.toString());
    }

    @SuppressWarnings("unchecked")
    public <T> T get(NamespacedKey key, PersistentDataType<T> type) {
        CompoundTag nbt = nbt(false);
        if (nbt == null || key == null || type == null || !nbt.contains(key.toString())) {
            return null;
        }
        String name = key.toString();
        Class<T> cls = type.getType();
        if (cls == String.class) {
            return (T) nbt.getString(name);
        }
        if (cls == Integer.class) {
            return (T) Integer.valueOf(nbt.getInt(name));
        }
        if (cls == Byte.class) {
            return (T) Byte.valueOf(nbt.getByte(name));
        }
        if (cls == Long.class) {
            return (T) Long.valueOf(nbt.getLong(name));
        }
        if (cls == Double.class) {
            return (T) Double.valueOf(nbt.getDouble(name));
        }
        if (cls == Float.class) {
            return (T) Float.valueOf(nbt.getFloat(name));
        }
        return null;
    }

    public <T> void set(NamespacedKey key, PersistentDataType<T> type, T value) {
        if (key == null || type == null || value == null) {
            return;
        }
        CompoundTag nbt = nbt(true);
        if (nbt == null) {
            return;
        }
        String name = key.toString();
        if (value instanceof String s) {
            nbt.putString(name, s);
        } else if (value instanceof Integer i) {
            nbt.putInt(name, i);
        } else if (value instanceof Byte b) {
            nbt.putByte(name, b);
        } else if (value instanceof Long l) {
            nbt.putLong(name, l);
        } else if (value instanceof Double d) {
            nbt.putDouble(name, d);
        } else if (value instanceof Float f) {
            nbt.putFloat(name, f);
        }
    }

    public <T> T get(String key, PersistentDataType<T> type) {
        return get(NamespacedKey.fromString(key), type);
    }

    public <T> T getOrDefault(String key, PersistentDataType<T> type, T def) {
        return getOrDefault(NamespacedKey.fromString(key), type, def);
    }

    public <T> void set(String key, PersistentDataType<T> type, T value) {
        set(NamespacedKey.fromString(key), type, value);
    }

    public void remove(NamespacedKey key) {
        CompoundTag nbt = nbt(false);
        if (nbt != null && key != null) {
            nbt.remove(key.toString());
        }
    }
}
