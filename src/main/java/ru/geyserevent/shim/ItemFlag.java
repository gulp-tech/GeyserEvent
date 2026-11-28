package ru.geyserevent.shim;

/** No-op Bukkit item flags (Bedrock has no equivalent hide-flags API). */
public enum ItemFlag {
    HIDE_ENCHANTS,
    HIDE_ATTRIBUTES,
    HIDE_UNBREAKABLE,
    HIDE_DESTROYS,
    HIDE_PLACED_ON,
    HIDE_POTION_EFFECTS,
    HIDE_DYE,
    HIDE_ARMOR_TRIM
}
