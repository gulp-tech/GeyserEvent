package ru.geyserevent.shim;

/** No-op Java attribute handle. */
public final class Attribute {
    private final String key;

    public Attribute(String key) {
        this.key = key;
    }

    public String getKey() {
        return key;
    }
}
