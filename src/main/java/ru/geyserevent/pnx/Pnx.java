package ru.geyserevent.pnx;

import ru.geyserevent.shim.*;
import org.powernukkitx.utils.Config;

import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.block.Block;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.entity.EntityLiving;
import org.powernukkitx.entity.effect.Effect;
import org.powernukkitx.entity.item.EntityItem;
import org.powernukkitx.inventory.fake.FakeInventory;
import org.powernukkitx.inventory.fake.FakeInventoryType;
import org.powernukkitx.item.Item;
import org.powernukkitx.item.enchantment.Enchantment;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Location;
import org.powernukkitx.level.Sound;
import org.powernukkitx.level.particle.FlameParticle;
import org.powernukkitx.level.particle.Particle;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.nbt.tag.CompoundTag;
import org.powernukkitx.plugin.Plugin;
import org.powernukkitx.scheduler.TaskHandler;
import org.powernukkitx.utils.DummyBossBar;

import java.io.File;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * PowerNukkitX helpers used by the ported event managers.
 */
public final class Pnx {

    public static final String AIR = "minecraft:air";
    public static final Item AIR_ITEM = Item.AIR;

    private Pnx() {
    }

    public static String id(String raw) {
        if (raw == null || raw.isBlank()) {
            return AIR;
        }
        String value = raw.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        int colon = value.indexOf(':');
        if (colon >= 0) {
            value = value.substring(colon + 1);
        }
        return "minecraft:" + value;
    }

    public static String bukkitName(String id) {
        if (id == null || id.isBlank()) {
            return "AIR";
        }
        String value = id.trim();
        int colon = value.indexOf(':');
        if (colon >= 0) {
            value = value.substring(colon + 1);
        }
        int bracket = value.indexOf('[');
        if (bracket >= 0) {
            value = value.substring(0, bracket);
        }
        return value.toUpperCase(Locale.ROOT);
    }

    public static boolean isAir(String id) {
        if (id == null || id.isBlank()) {
            return true;
        }
        String name = bukkitName(id);
        return name.equals("AIR") || name.equals("CAVE_AIR") || name.equals("VOID_AIR") || name.equals("LIGHT");
    }

    public static boolean isAir(Item item) {
        return item == null || item.isNull() || item.getCount() <= 0 || isAir(item.getId());
    }

    public static boolean isAir(Block block) {
        return block == null || block.isAir() || isAir(block.getId());
    }

    public static boolean isSolid(Block block) {
        return block != null && block.isSolid();
    }

    public static void setType(Block block, String id) {
        if (block == null || block.getLevel() == null) {
            return;
        }
        block.getLevel().setBlock(
                block.getFloorX(), block.getFloorY(), block.getFloorZ(),
                Block.get(id(id)), true, true);
    }

    public static boolean alive(Entity entity) {
        return entity != null && entity.isAlive() && !entity.isClosed();
    }

    public static void remove(Entity entity) {
        if (entity != null && !entity.isClosed()) {
            entity.close();
        }
    }

    public static void damage(Entity entity, double amount) {
        if (entity != null) {
            entity.attack((float) amount);
        }
    }

    public static void velocity(Entity entity, Vector3 vector) {
        if (entity != null && vector != null) {
            entity.setMotion(vector);
        }
    }

    public static Vector3 direction(Location location) {
        if (location == null) {
            return new Vector3(0, 0, 1);
        }
        double yaw = Math.toRadians(location.getYaw());
        return new Vector3(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    public static void removeEffect(EntityLiving entity, String name) {
        if (entity == null) {
            return;
        }
        Effect effect = Effect.get(id(name));
        if (effect != null) {
            entity.removeEffect(effect.getId());
        }
    }

    public static void actionBar(Player player, String message) {
        if (player != null && message != null) {
            player.sendActionBar(message);
        }
    }

    public static void sound(Location location, String bukkitSound) {
        if (location == null || bukkitSound == null) {
            return;
        }
        play(location, bukkitSound.toLowerCase(Locale.ROOT).replace("entity_", "mob.").replace("block_", "block.").replace(' ', '_').replace('_', '.'));
    }

    public static boolean idEq(String a, String b) {
        return bukkitName(a).equals(bukkitName(b));
    }

    public static boolean idEq(Block block, String id) {
        return block != null && idEq(block.getId(), id);
    }

    public static boolean idEq(Item item, String id) {
        return item != null && idEq(item.getId(), id);
    }

    public static Item item(String id) {
        return item(id, 1);
    }

    public static Item item(String id, int count) {
        if (isAir(id) || count <= 0) {
            return Item.AIR;
        }
        try {
            Item created = Item.get(id(id));
            if (created == null || created.isNull()) {
                return Item.AIR;
            }
            created.setCount(Math.max(1, count));
            return created;
        } catch (Throwable ignored) {
            return Item.AIR;
        }
    }

    public static Item item(Item template, int count) {
        if (isAir(template)) {
            return Item.AIR;
        }
        Item clone = template.clone();
        clone.setCount(Math.max(1, count));
        return clone;
    }

    public static Item named(Item item, String name, java.util.List<String> lore) {
        if (isAir(item)) {
            return item;
        }
        if (name != null && !name.isEmpty()) {
            item.setCustomName(name);
        }
        if (lore != null && !lore.isEmpty()) {
            item.setLore(lore.toArray(String[]::new));
        }
        return item;
    }

    public static Item appendLore(Item item, java.util.List<String> extra) {
        if (isAir(item) || extra == null || extra.isEmpty()) {
            return item;
        }
        java.util.List<String> lore = new java.util.ArrayList<>();
        String[] current = item.getLore();
        if (current != null) {
            lore.addAll(java.util.List.of(current));
        }
        lore.addAll(extra);
        item.setLore(lore.toArray(String[]::new));
        return item;
    }

    public static void enchant(Item item, Map<String, Integer> enchants) {
        if (isAir(item) || enchants == null || enchants.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Integer> entry : enchants.entrySet()) {
            Enchantment enchantment;
            try {
                String key = id(entry.getKey());
                if (key.startsWith("minecraft:")) {
                    key = key.substring("minecraft:".length());
                }
                enchantment = Enchantment.getEnchantment(key);
            } catch (Throwable ignored) {
                continue;
            }
            if (enchantment == null) {
                continue;
            }
            int level = Math.max(1, entry.getValue() == null ? 1 : entry.getValue());
            try {
                item.addEnchantment(enchantment.setLevel(level, false));
            } catch (Throwable ignored) {
            }
        }
    }

    public static Location loc(Level level, double x, double y, double z) {
        return new Location(x, y, z, level);
    }

    public static Location loc(Level level, double x, double y, double z, double yaw, double pitch) {
        return new Location(x, y, z, yaw, pitch, level);
    }

    public static Location copy(Location location) {
        if (location == null) {
            return null;
        }
        return new Location(location.getX(), location.getY(), location.getZ(),
                location.getYaw(), location.getPitch(), location.getLevel());
    }

    public static Location add(Location location, double x, double y, double z) {
        if (location == null) {
            return null;
        }
        return new Location(location.getX() + x, location.getY() + y, location.getZ() + z,
                location.getYaw(), location.getPitch(), location.getLevel());
    }

    public static Level world(String name) {
        if (name == null || name.isBlank()) {
            return Server.getInstance().getDefaultLevel();
        }
        Level level = Server.getInstance().getLevelByName(name);
        return level != null ? level : Server.getInstance().getDefaultLevel();
    }

    public static Collection<Player> players() {
        return Server.getInstance().getOnlinePlayers().values();
    }

    public static Player player(UUID uuid) {
        return uuid == null ? null : Server.getInstance().getPlayer(uuid).orElse(null);
    }

    public static Entity entity(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        for (Level level : Server.getInstance().getLevels().values()) {
            for (Entity entity : level.getEntities()) {
                if (uuid.equals(entity.getUniqueId())) {
                    return entity;
                }
            }
        }
        return null;
    }

    public static void broadcast(String message) {
        Server.getInstance().broadcastMessage(message);
    }

    public static TaskHandler later(Plugin plugin, Runnable task, int ticks) {
        return Server.getInstance().getScheduler().scheduleDelayedTask(plugin, task, Math.max(1, ticks));
    }

    public static TaskHandler repeat(Plugin plugin, Runnable task, int delay, int period) {
        return Server.getInstance().getScheduler().scheduleDelayedRepeatingTask(
                plugin, task, Math.max(1, delay), Math.max(1, period));
    }

    public static TaskHandler now(Plugin plugin, Runnable task) {
        return Server.getInstance().getScheduler().scheduleTask(plugin, task);
    }

    public static void cancel(TaskHandler handler) {
        if (handler != null) {
            handler.cancel();
        }
    }

    public static Block block(Location location) {
        if (location == null || location.getLevel() == null) {
            return Block.get(AIR);
        }
        return location.getLevel().getBlock(location.getFloorX(), location.getFloorY(), location.getFloorZ());
    }

    public static String blockId(Location location) {
        return block(location).getId();
    }

    public static void setBlock(Location location, String id) {
        if (location == null || location.getLevel() == null) {
            return;
        }
        String clean = id == null ? AIR : id;
        int bracket = clean.indexOf('[');
        if (bracket >= 0) {
            clean = clean.substring(0, bracket);
        }
        location.getLevel().setBlock(location, Block.get(id(clean)), true, true);
    }

    public static Entity spawn(Location location, String type) {
        if (location == null || location.getLevel() == null) {
            return null;
        }
        Entity entity = Entity.createEntity(id(type), location);
        if (entity != null) {
            entity.spawnToAll();
        }
        return entity;
    }

    public static EntityItem drop(Location location, Item item) {
        if (location == null || location.getLevel() == null || isAir(item)) {
            return null;
        }
        EntityItem[] dropped = location.getLevel().dropItemAndGetEntities(location, item);
        return dropped != null && dropped.length > 0 ? dropped[0] : null;
    }

    public static void play(Location location, String sound) {
        if (location == null || location.getLevel() == null || sound == null) {
            return;
        }
        location.getLevel().addSound(location, sound.toLowerCase(Locale.ROOT).replace('_', '.'));
    }

    public static void play(Location location, Sound sound) {
        if (location == null || location.getLevel() == null || sound == null) {
            return;
        }
        location.getLevel().addSound(location, sound);
    }

    public static void particle(Location location) {
        if (location == null || location.getLevel() == null) {
            return;
        }
        location.getLevel().addParticle(new FlameParticle(location));
    }

    public static void particle(Location location, Particle particle) {
        if (location == null || location.getLevel() == null || particle == null) {
            return;
        }
        location.getLevel().addParticle(particle);
    }

    public static Effect effect(String name, int duration, int amplifier) {
        Effect effect = Effect.get(id(name));
        if (effect == null) {
            return null;
        }
        return effect.setDuration(Math.max(1, duration)).setAmplifier(Math.max(0, amplifier)).setVisible(true);
    }

    public static void addEffect(EntityLiving entity, String name, int duration, int amplifier) {
        if (entity == null) {
            return;
        }
        Effect effect = effect(name, duration, amplifier);
        if (effect != null) {
            entity.addEffect(effect);
        }
    }

    public static void tag(Entity entity, String key, boolean value) {
        if (entity == null) {
            return;
        }
        entity.getNbt().putBoolean(key, value);
    }

    public static boolean tagged(Entity entity, String key) {
        return entity != null && entity.getNbt() != null && entity.getNbt().getBoolean(key);
    }

    public static void tagItem(Item item, String key, String value) {
        if (isAir(item)) {
            return;
        }
        CompoundTag nbt = item.getOrCreateNbt();
        nbt.putString(key, value);
    }

    public static String itemTag(Item item, String key) {
        if (isAir(item) || item.getNbt() == null) {
            return null;
        }
        return item.getNbt().contains(key) ? item.getNbt().getString(key) : null;
    }

    /**
     * Bedrock GUI without a fake chest block above the player.
     * Uses {@link FakeInventoryType#ENTITY} (same idea as GeyserMC Java inventories:
     * an invisible container entity, not a client-side chest at +2 Y).
     */
    @FunctionalInterface
    public interface MenuClick {
        void click(Player player, int slot, Item incoming);
    }

    public static FakeInventory menu(String title, int size, BiConsumer<Player, Integer> onClick) {
        return menu(title, size, (player, slot, incoming) -> {
            if (onClick != null) {
                onClick.accept(player, slot);
            }
        });
    }

    public static FakeInventory menu(String title, int size, MenuClick onClick) {
        int slots = size > 27 ? 54 : 27;
        FakeInventory inventory = new FakeInventory(FakeInventoryType.ENTITY, title == null ? "" : title, slots);
        inventory.setDefaultItemHandler((fake, slot, oldItem, newItem, event) -> {
            event.setCancelled(true);
            if (onClick != null) {
                Item incoming = newItem != null && !isAir(newItem) ? newItem : Item.AIR;
                onClick.click(event.getPlayer(), slot, incoming);
            }
        });
        return inventory;
    }

    public static Item button(String id, String name, List<String> lore) {
        List<String> colored = new java.util.ArrayList<>();
        if (lore != null) {
            for (String line : lore) {
                colored.add(ru.geyserevent.util.ColorUtil.color(line));
            }
        }
        return named(item(id, 1), ru.geyserevent.util.ColorUtil.color(name), colored);
    }

    public static void open(Player player, FakeInventory inventory) {
        if (player != null && inventory != null) {
            player.addWindow(inventory);
        }
    }

    public static org.powernukkitx.utils.Config yaml(File file) {
        return new org.powernukkitx.utils.Config(file);
    }

    public static Vector3 vec(double x, double y, double z) {
        return new Vector3(x, y, z);
    }

    public static final class SharedBar {
        private final Map<UUID, DummyBossBar> bars = new ConcurrentHashMap<>();
        private String title;
        private float length = 100f;

        public SharedBar(String title) {
            this.title = title == null ? "" : title;
        }

        public void setTitle(String title) {
            this.title = title == null ? "" : title;
            bars.values().forEach(bar -> bar.setText(this.title));
        }

        public void setProgress(double progress) {
            this.length = (float) (Math.max(0.0, Math.min(1.0, progress)) * 100.0);
            bars.values().forEach(bar -> bar.setLength(this.length));
        }

        public void addPlayer(Player player) {
            if (player == null) {
                return;
            }
            DummyBossBar existing = bars.remove(player.getUniqueId());
            if (existing != null) {
                existing.destroy();
            }
            DummyBossBar bar = new DummyBossBar.Builder(player).text(title).length(length).build();
            bar.create();
            bars.put(player.getUniqueId(), bar);
        }

        public void removePlayer(Player player) {
            if (player == null) {
                return;
            }
            DummyBossBar bar = bars.remove(player.getUniqueId());
            if (bar != null) {
                bar.destroy();
            }
        }

        public void removeAll() {
            bars.values().forEach(DummyBossBar::destroy);
            bars.clear();
        }

        public boolean hasPlayer(Player player) {
            return player != null && bars.containsKey(player.getUniqueId());
        }
    }
}
