package ru.geyserevent.shim;

/** Bukkit PDC type tokens. */
public final class PersistentDataType<T> {

    public static final PersistentDataType<String> STRING = new PersistentDataType<>(String.class);
    public static final PersistentDataType<Integer> INTEGER = new PersistentDataType<>(Integer.class);
    public static final PersistentDataType<Byte> BYTE = new PersistentDataType<>(Byte.class);
    public static final PersistentDataType<Long> LONG = new PersistentDataType<>(Long.class);
    public static final PersistentDataType<Double> DOUBLE = new PersistentDataType<>(Double.class);
    public static final PersistentDataType<Float> FLOAT = new PersistentDataType<>(Float.class);

    private final Class<T> type;

    private PersistentDataType(Class<T> type) {
        this.type = type;
    }

    public Class<T> getType() {
        return type;
    }
}
