package ru.geyserevent.boss;

import ru.geyserevent.shim.*;
import org.powernukkitx.utils.Config;

import org.powernukkitx.entity.EntityLiving;
import org.powernukkitx.event.entity.EntityDeathEvent;
import org.powernukkitx.item.Item;
import org.powernukkitx.level.Location;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.config.PluginConfig;
import ru.geyserevent.pnx.Pnx;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Лут и опыт с приспешников босса. Качество падает по мере затяжки ивента.
 */
public class MinionLootManager {

    private final GeyserEventPlugin plugin;

    public MinionLootManager(GeyserEventPlugin plugin) {
        this.plugin = plugin;
    }

    public double getLootQualityMultiplier() {
        int elapsed = plugin.getRiftManager().getSecondsElapsed();
        int maxSeconds = Math.max(60, plugin.getPluginConfig().getDurationMinutes() * 60);
        double progress = (double) elapsed / (double) maxSeconds;
        if (progress <= 0.25) {
            return 1.0;
        } else if (progress <= 0.50) {
            return 0.65;
        } else if (progress <= 0.75) {
            return 0.35;
        }
        return 0.15;
    }

    public void handleMinionDeath(EntityDeathEvent event) {
        event.setDrops(new Item[0]);
        PluginConfig cfg = plugin.getPluginConfig();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double quality = getLootQualityMultiplier();
        int rawExp = rnd.nextInt(cfg.getMinionMinExp(), cfg.getMinionMaxExp() + 1);
        int xp = cfg.isMinionLootEnabled() ? Math.max(5, (int) Math.round(rawExp * quality)) : 25;
        if (event.getEntity() != null && event.getEntity().getLevel() != null) {
            event.getEntity().getLevel().dropExpOrb(event.getEntity().getLocation(), xp);
        }
        if (!cfg.isMinionLootEnabled()) {
            return;
        }

        if (!(event.getEntity() instanceof EntityLiving minion)) {
            return;
        }
        Location loc = minion.getLocation();
        List<Item> generatedDrops = new ArrayList<>();

        for (PluginConfig.LootItemConfig entry : cfg.getMinionLootItems()) {
            String mat = entry.material();
            if (quality <= 0.35 && (entry.rare()
                    || Pnx.idEq(mat, "diamond_block")
                    || Pnx.idEq(mat, "gold_block"))) {
                continue;
            }
            if (quality <= 0.15 && (Pnx.idEq(mat, "diamond")
                    || Pnx.idEq(mat, "golden_apple")
                    || Pnx.idEq(mat, "ghast_tear"))) {
                continue;
            }
            double effectiveChance = entry.rare()
                    ? entry.chancePercent() * (quality * quality)
                    : entry.chancePercent() * quality;
            if (rnd.nextDouble(0.0, 100.0) <= effectiveChance) {
                int baseAmount = (entry.minAmount() >= entry.maxAmount())
                        ? entry.minAmount()
                        : rnd.nextInt(entry.minAmount(), entry.maxAmount() + 1);
                int scaledAmount = Math.max(1, (int) Math.round(baseAmount * quality));
                generatedDrops.add(Pnx.item(mat, scaledAmount));
                if (entry.rare()) {
                    Pnx.particle(Pnx.add(loc, 0, 1.0, 0));
                    Pnx.play(loc, "block.amethyst_block.chime");
                }
            }
        }

        if (generatedDrops.isEmpty()) {
            if (quality >= 0.5) {
                generatedDrops.add(Pnx.item("gold_ingot", rnd.nextInt(2, 5)));
                generatedDrops.add(Pnx.item("blaze_rod", rnd.nextInt(1, 3)));
            } else {
                generatedDrops.add(Pnx.item("quartz", rnd.nextInt(1, 3)));
                generatedDrops.add(Pnx.item("gold_nugget", rnd.nextInt(2, 5)));
            }
        }

        event.setDrops(generatedDrops.toArray(Item[]::new));
        Pnx.particle(Pnx.add(loc, 0, 0.8, 0));
    }
}
