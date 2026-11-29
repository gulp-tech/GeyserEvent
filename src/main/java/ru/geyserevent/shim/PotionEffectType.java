package ru.geyserevent.shim;

import java.util.Locale;

public final class PotionEffectType {

    public static final PotionEffectType SPEED = of("speed");
    public static final PotionEffectType SLOWNESS = of("slowness");
    public static final PotionEffectType HASTE = of("haste");
    public static final PotionEffectType MINING_FATIGUE = of("mining_fatigue");
    public static final PotionEffectType STRENGTH = of("strength");
    public static final PotionEffectType INSTANT_HEALTH = of("instant_health");
    public static final PotionEffectType INSTANT_DAMAGE = of("instant_damage");
    public static final PotionEffectType JUMP_BOOST = of("jump_boost");
    public static final PotionEffectType NAUSEA = of("nausea");
    public static final PotionEffectType REGENERATION = of("regeneration");
    public static final PotionEffectType RESISTANCE = of("resistance");
    public static final PotionEffectType FIRE_RESISTANCE = of("fire_resistance");
    public static final PotionEffectType WATER_BREATHING = of("water_breathing");
    public static final PotionEffectType INVISIBILITY = of("invisibility");
    public static final PotionEffectType BLINDNESS = of("blindness");
    public static final PotionEffectType NIGHT_VISION = of("night_vision");
    public static final PotionEffectType HUNGER = of("hunger");
    public static final PotionEffectType WEAKNESS = of("weakness");
    public static final PotionEffectType POISON = of("poison");
    public static final PotionEffectType WITHER = of("wither");
    public static final PotionEffectType HEALTH_BOOST = of("health_boost");
    public static final PotionEffectType ABSORPTION = of("absorption");
    public static final PotionEffectType SATURATION = of("saturation");
    public static final PotionEffectType GLOWING = of("glowing");
    public static final PotionEffectType LEVITATION = of("levitation");
    public static final PotionEffectType LUCK = of("luck");
    public static final PotionEffectType UNLUCK = of("unluck");
    public static final PotionEffectType SLOW_FALLING = of("slow_falling");
    public static final PotionEffectType CONDUIT_POWER = of("conduit_power");
    public static final PotionEffectType DOLPHINS_GRACE = of("dolphins_grace");
    public static final PotionEffectType BAD_OMEN = of("bad_omen");
    public static final PotionEffectType HERO_OF_THE_VILLAGE = of("hero_of_the_village");
    public static final PotionEffectType DARKNESS = of("darkness");

    private final String id;

    private PotionEffectType(String id) {
        this.id = id;
    }

    public static PotionEffectType of(String id) {
        return new PotionEffectType(id == null ? "speed" : id.toLowerCase(Locale.ROOT));
    }

    public static PotionEffectType getByName(String name) {
        return of(name);
    }

    public String getId() {
        return id;
    }
}
