package ru.geyserevent.shim;

import org.powernukkitx.plugin.Plugin;

import java.util.Locale;
import java.util.Objects;

/** Bukkit-compatible item/entity tag key backed by PNX NBT string keys. */
public final class NamespacedKey {

    private final String namespace;
    private final String key;

    public NamespacedKey(Plugin plugin, String key) {
        this("geyserevent", key);
    }

    public NamespacedKey(String namespace, String key) {
        this.namespace = namespace == null || namespace.isBlank() ? "geyserevent" : namespace.toLowerCase(Locale.ROOT);
        this.key = key == null ? "" : key.toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    public static NamespacedKey minecraft(String key) {
        return new NamespacedKey("minecraft", key);
    }

    public static NamespacedKey fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return new NamespacedKey("geyserevent", "unknown");
        }
        int colon = raw.indexOf(':');
        if (colon < 0) {
            return new NamespacedKey("geyserevent", raw);
        }
        return new NamespacedKey(raw.substring(0, colon), raw.substring(colon + 1));
    }

    public String getNamespace() {
        return namespace;
    }

    public String getKey() {
        return key;
    }

    @Override
    public String toString() {
        return namespace + ":" + key;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof NamespacedKey other)) {
            return false;
        }
        return namespace.equals(other.namespace) && key.equals(other.key);
    }

    @Override
    public int hashCode() {
        return Objects.hash(namespace, key);
    }
}
