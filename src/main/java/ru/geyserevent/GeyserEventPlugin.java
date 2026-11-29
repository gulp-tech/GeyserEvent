package ru.geyserevent;

import ru.geyserevent.shim.*;
import org.powernukkitx.utils.Config;

import org.powernukkitx.command.PluginCommand;
import org.powernukkitx.plugin.PluginBase;
import ru.geyserevent.command.GiftCommand;
import ru.geyserevent.command.NewYearCommand;
import ru.geyserevent.fishing.FishingEventManager;
import ru.geyserevent.newyear.NewYearEventManager;
import ru.geyserevent.ronaldo.RonaldoEventManager;
import ru.geyserevent.skibidi.SkibidiToiletManager;
import ru.geyserevent.wind.GravityHoardManager;
import ru.geyserevent.boss.BossAbilityController;
import ru.geyserevent.boss.MinionLootManager;
import ru.geyserevent.cauldron.AlchemistSchematicManager;
import ru.geyserevent.command.EventPlayerCommand;
import ru.geyserevent.command.FishingCommand;
import ru.geyserevent.command.KladCommand;
import ru.geyserevent.command.RiftCommand;

import ru.geyserevent.config.PluginConfig;
import ru.geyserevent.event.InfernalRiftManager;
import ru.geyserevent.excavation.BeachSchematicManager;
import ru.geyserevent.excavation.BrushLootGuiManager;
import ru.geyserevent.excavation.BrushLootManager;
import ru.geyserevent.hook.BedrockService;
import ru.geyserevent.hook.PlayerPointsHook;
import ru.geyserevent.hud.BedrockPackManager;
import ru.geyserevent.summon.SummonAltarManager;
import ru.geyserevent.listener.RiftEventListener;
import ru.geyserevent.mine.AncientMineManager;
import ru.geyserevent.mine.MinerBackpackManager;
import ru.geyserevent.schematic.RiftSchematicManager;


/**
 * Главный класс плагина GeyserEvent v1.8.1 — четыре анархических ивента:
 * 1) «Адский Разлом (Вторжение Босса)»
 * 2) «Пляжные Раскопки (Большая схема 31x31, 2-метровый Житель с кисточками по клику)»
 * 3) «Котёл Алхимика (Мистическое болото 31x31, сбор реагентов и варка в котле)»
 * 4) Постоянный ивент «Шахта Древних (Жила Жеод, 45x45, 3D-Рюкзак на спине)» на координатах 0 ~ 0
 * Нативная Bedrock-версия для PowerNukkitX.
 */
public final class GeyserEventPlugin extends PluginBase {

    private PluginConfig pluginConfig;
    private BedrockService bedrockService;
    private PlayerPointsHook playerPointsHook;
    private RiftSchematicManager schematicManager;
    private BeachSchematicManager beachSchematicManager;
    private AlchemistSchematicManager alchemistSchematicManager;
    private AncientMineManager ancientMineManager;
    private MinerBackpackManager minerBackpackManager;
    private BrushLootManager brushLootManager;
    private BrushLootGuiManager brushLootGuiManager;
    private BedrockPackManager bedrockPackManager;
    private MinionLootManager minionLootManager;
    private BossAbilityController abilityController;
    private SummonAltarManager summonAltarManager;
    private InfernalRiftManager riftManager;
    private RiftCommand riftCommand;
    private GravityHoardManager gravityHoardManager;
    private SkibidiToiletManager skibidiToiletManager;
    private RonaldoEventManager ronaldoEventManager;
    private FishingEventManager fishingEventManager;
    private NewYearEventManager newYearEventManager;

    @Override
    public void onEnable() {
        // 1. Загрузка конфигурации config.yml
        this.pluginConfig = new PluginConfig(this);

        // 2. Инициализация PNX-интеграций и нативной Bedrock-среды
        this.bedrockService = new BedrockService(this);
        this.playerPointsHook = new PlayerPointsHook(this);

        // 3. Менеджеры схем, лута, 3D-рюкзака, GUI-меню и HUD
        this.schematicManager = new RiftSchematicManager(this);
        this.beachSchematicManager = new BeachSchematicManager(this);
        this.alchemistSchematicManager = new AlchemistSchematicManager(this);
        this.brushLootManager = new BrushLootManager(this);
        this.brushLootGuiManager = new BrushLootGuiManager(this);
        this.minerBackpackManager = new MinerBackpackManager(this);
        this.ancientMineManager = new AncientMineManager(this);
        this.bedrockPackManager = new BedrockPackManager(this);
        this.minionLootManager = new MinionLootManager(this);

        // 4. Контроллер способностей босса и главный менеджер ивентов
        this.abilityController = new BossAbilityController(this);
        this.riftManager = new InfernalRiftManager(this);

        // 4a. Призывные ивенты: алтари призыва босса (спецблоки с кастомными текстурами)
        this.summonAltarManager = new SummonAltarManager(this);

        this.gravityHoardManager = new GravityHoardManager(this);
        this.skibidiToiletManager = null;
        this.ronaldoEventManager = null;
        this.fishingEventManager = boot("Fishing", () -> new FishingEventManager(this));
        this.newYearEventManager = boot("NewYear", () -> new NewYearEventManager(this));

        // 5. Регистрация слушателей событий
        try {
            getServer().getPluginManager().registerEvents(new RiftEventListener(this), this);
        } catch (Throwable t) {
            getLogger().error("GeyserEvent: слушатель не зарегистрирован: " + t.getMessage());
        }

        bindCommand("event", boot("EventPlayerCommand", () -> new EventPlayerCommand(this)));
        this.riftCommand = boot("RiftCommand", () -> new RiftCommand(this));
        if (this.riftCommand != null) {
            bindCommand("rift", this.riftCommand);
            bindCommand("razlom", this.riftCommand);
            bindCommand("cauldronmenu", this.riftCommand);
            bindCommand("minemenu", this.riftCommand);
        }
        bindCommand("klad", boot("KladCommand", () -> new KladCommand(this)));
        bindCommand("fishing", boot("FishingCommand", () -> new FishingCommand(this)));
        bindCommand("newyear", boot("NewYearCommand", () -> new NewYearCommand(this)));
        bindCommand("gifts", boot("GiftCommand", () -> new GiftCommand(this)));

        getServer().getScheduler().scheduleDelayedTask(this, () -> {
            runSafe("ancient-mine", () -> {
                if (this.ancientMineManager != null) {
                    this.ancientMineManager.initializePermanentMine();
                }
            });
            runSafe("skibidi-cleanup", () -> {
                if (this.skibidiToiletManager != null) {
                    this.skibidiToiletManager.cleanupOrphanSchematic();
                }
            });
            runSafe("ronaldo-cleanup", () -> {
                if (this.ronaldoEventManager != null) {
                    this.ronaldoEventManager.cleanupOrphanSchematic();
                }
            });
            runSafe("fishing-cleanup", () -> {
                if (this.fishingEventManager != null) {
                    this.fishingEventManager.cleanupOrphanSchematic();
                }
            });
            runSafe("newyear-cleanup", () -> {
                if (this.newYearEventManager != null) {
                    this.newYearEventManager.cleanupOrphanSchematic();
                }
            });
        }, 20);

        getLogger().info("==================================================");
        getLogger().info(" GeyserEvent запущен на PowerNukkitX.");
        getLogger().info(" Временные ивенты: Разлом, Раскопки, Котёл, Гейзер, Рыбалка (пришельцы удалены, скибиди/CR7 выключены)");
        getLogger().info(" Постоянный ивент: Шахта Древних crater-lobby (v9) + подъём на 0 ~ 0");
        getLogger().info("==================================================");
    }

    @Override
    public void onDisable() {
        if (this.minerBackpackManager != null) {
            this.minerBackpackManager.saveData();
            this.minerBackpackManager.shutdownVisualBackpacks();
        }
        if (this.ancientMineManager != null) {
            this.ancientMineManager.shutdownMine(true);
        }
        if (this.summonAltarManager != null) {
            this.summonAltarManager.shutdown();
        }
        if (this.gravityHoardManager != null && this.gravityHoardManager.isActive()) {
            getLogger().info("Завершение ивента «Сердце Ветра» и откат схемы...");
            this.gravityHoardManager.stopEvent();
        }
        if (this.skibidiToiletManager != null && this.skibidiToiletManager.isActive()) {
            getLogger().info("Завершение ивента «Шкибиди Туалет» и откат схемы...");
            this.skibidiToiletManager.stopEvent();
        } else if (this.skibidiToiletManager != null) {
            this.skibidiToiletManager.cleanupOrphanSchematic();
        }
        if (this.ronaldoEventManager != null && this.ronaldoEventManager.isActive()) {
            getLogger().info("Завершение ивента «Роналду» и откат схемы...");
            this.ronaldoEventManager.stopEvent();
        } else if (this.ronaldoEventManager != null) {
            this.ronaldoEventManager.cleanupOrphanSchematic();
        }
        if (this.fishingEventManager != null && this.fishingEventManager.isActive()) {
            getLogger().info("Завершение ивента «Рыбалка» и откат схемы...");
            this.fishingEventManager.stopEvent();
        } else if (this.fishingEventManager != null) {
            this.fishingEventManager.cleanupOrphanSchematic();
        }
        if (this.newYearEventManager != null && this.newYearEventManager.isActive()) {
            getLogger().info("Завершение ивента «Новый год» и откат схемы...");
            this.newYearEventManager.stopEvent();
        } else if (this.newYearEventManager != null) {
            this.newYearEventManager.cleanupOrphanSchematic();
        }
        if (this.riftManager != null && this.riftManager.isActive()) {
            getLogger().info("Завершение активного ивента и откат схемы...");
            this.riftManager.stopEvent(false);
        } else {
            if (this.schematicManager != null) {
                this.schematicManager.restoreSchematic();
            }
            if (this.beachSchematicManager != null) {
                this.beachSchematicManager.restoreActiveSchematic();
            }
            if (this.alchemistSchematicManager != null) {
                this.alchemistSchematicManager.restoreActiveSchematic();
            }
        }
        getLogger().info("GeyserEvent выключен.");
    }

    public PluginConfig getPluginConfig() {
        return pluginConfig;
    }

    public BedrockService getBedrockService() {
        return bedrockService;
    }

    public PlayerPointsHook getPlayerPointsHook() {
        return playerPointsHook;
    }

    public RiftSchematicManager getSchematicManager() {
        return schematicManager;
    }

    public BeachSchematicManager getBeachSchematicManager() {
        return beachSchematicManager;
    }

    public AlchemistSchematicManager getAlchemistSchematicManager() {
        return alchemistSchematicManager;
    }

    public AncientMineManager getAncientMineManager() {
        return ancientMineManager;
    }

    public MinerBackpackManager getMinerBackpackManager() {
        return minerBackpackManager;
    }

    public BrushLootManager getBrushLootManager() {
        return brushLootManager;
    }

    public BrushLootGuiManager getBrushLootGuiManager() {
        return brushLootGuiManager;
    }

    public GravityHoardManager getGravityHoardManager() { return gravityHoardManager; }

    public SkibidiToiletManager getSkibidiToiletManager() { return skibidiToiletManager; }

    public RonaldoEventManager getRonaldoEventManager() { return ronaldoEventManager; }

    public FishingEventManager getFishingEventManager() { return fishingEventManager; }

    public NewYearEventManager getNewYearEventManager() { return newYearEventManager; }

    public BedrockPackManager getBedrockPackManager() {
        return bedrockPackManager;
    }

    public MinionLootManager getMinionLootManager() {
        return minionLootManager;
    }

    public BossAbilityController getAbilityController() {
        return abilityController;
    }

    public SummonAltarManager getSummonAltarManager() {
        return summonAltarManager;
    }

    public InfernalRiftManager getRiftManager() {
        return riftManager;
    }

    public RiftCommand getRiftCommand() {
        return riftCommand;
    }

    @Override
    public boolean onCommand(org.powernukkitx.command.CommandSender sender,
                             org.powernukkitx.command.Command command,
                             String label,
                             String[] args) {
        if (riftCommand != null) {
            return riftCommand.onCommand(sender, command, label, args);
        }
        sender.sendMessage("GeyserEvent: команда ещё не готова.");
        return true;
    }

    private void bindCommand(String name, org.powernukkitx.command.CommandExecutor executor) {
        if (executor == null) {
            return;
        }
        org.powernukkitx.command.PluginIdentifiableCommand command = getCommand(name);
        if (command instanceof org.powernukkitx.command.PluginCommand pluginCommand) {
            pluginCommand.setExecutor(executor);
        }
    }

    private <T> T boot(String name, java.util.function.Supplier<T> make) {
        try {
            return make.get();
        } catch (Throwable t) {
            getLogger().error("GeyserEvent: " + name + " не поднялся: " + t.getMessage());
            return null;
        }
    }

    private void runSafe(String name, Runnable task) {
        try {
            task.run();
        } catch (Throwable t) {
            getLogger().error("GeyserEvent: " + name + ": " + t.getMessage());
        }
    }
}
