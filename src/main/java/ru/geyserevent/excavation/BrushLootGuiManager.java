package ru.geyserevent.excavation;

import ru.geyserevent.pnx.Pnx;

import org.powernukkitx.Server;
import org.powernukkitx.level.Sound;
import org.powernukkitx.Player;
import org.powernukkitx.inventory.fake.FakeInventory;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.excavation.BrushLootManager.LootCategory;
import ru.geyserevent.util.ColorUtil;
import ru.geyserevent.util.VanillaEventLoot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Два режима GUI: предметы (лут) и проценты (шансы).
 * /rift menu — выбор режима, дальше список ивентов.
 */
public class BrushLootGuiManager {

    public enum GuiKind {
        LOOT,
        CHANCES
    }

    /** Paper 1.21+/26.x: getHolder() пустой, если getInventory() == null. */
    public static class GuiHolder implements InventoryHolder {
        private Inventory inventory;

        public void attach(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public static class HubHolder extends GuiHolder {
    }

    public static class MainMenuHolder extends GuiHolder {
        private final GuiKind kind;

        public MainMenuHolder(GuiKind kind) {
            this.kind = kind;
        }

        public GuiKind getKind() {
            return kind;
        }
    }

    public static class EventMenuHolder extends GuiHolder {
        private final LootCategory category;
        private final GuiKind kind;

        public EventMenuHolder(LootCategory category, GuiKind kind) {
            this.category = category;
            this.kind = kind;
        }

        public LootCategory getCategory() {
            return category;
        }

        public GuiKind getKind() {
            return kind;
        }
    }

    public static class TierMenuHolder extends GuiHolder {
        private final BrushTier tier;
        private final LootCategory category;
        private final GuiKind kind;
        private final int page;

        public TierMenuHolder(BrushTier tier, LootCategory category, GuiKind kind) {
            this(tier, category, kind, 0);
        }

        public TierMenuHolder(BrushTier tier, LootCategory category, GuiKind kind, int page) {
            this.tier = tier;
            this.category = category;
            this.kind = kind;
            this.page = Math.max(0, page);
        }

        public BrushTier getTier() {
            return tier;
        }

        public LootCategory getCategory() {
            return category;
        }

        public GuiKind getKind() {
            return kind;
        }

        public int getPage() {
            return page;
        }
    }

    public static class FlatLootHolder extends GuiHolder {
        private final String path;
        private final String title;
        private final String icon;
        private final boolean yamlList;
        private final GuiKind kind;
        private final int page;
        private final List<String> keys = new ArrayList<>();

        public FlatLootHolder(String path, String title, String icon, boolean yamlList, GuiKind kind) {
            this(path, title, icon, yamlList, kind, 0);
        }

        public FlatLootHolder(String path, String title, String icon, boolean yamlList, GuiKind kind, int page) {
            this.path = path;
            this.title = title;
            this.icon = icon;
            this.yamlList = yamlList;
            this.kind = kind;
            this.page = Math.max(0, page);
        }

        public GuiKind getKind() {
            return kind;
        }

        public int getPage() {
            return page;
        }
    }

    public static class WindMenuHolder extends GuiHolder {
        private final GuiKind kind;

        public WindMenuHolder(GuiKind kind) {
            this.kind = kind;
        }

        public GuiKind getKind() {
            return kind;
        }
    }

    public static class NewyearMenuHolder extends GuiHolder {
        private final GuiKind kind;

        public NewyearMenuHolder(GuiKind kind) {
            this.kind = kind;
        }

        public GuiKind getKind() {
            return kind;
        }
    }

    private final GeyserEventPlugin plugin;

    public BrushLootGuiManager(GeyserEventPlugin plugin) {
        this.plugin = plugin;
    }

    private Inventory createGui(GuiHolder holder, int size, String title) {
        Inventory inv = Bukkit.createInventory(holder, size, title);
        holder.attach(inv);
        return inv;
    }

    private boolean isTopClick(InventoryClickEvent event, Inventory top) {
        int raw = event.getRawSlot();
        return raw >= 0 && raw < top.getSize();
    }

    @SuppressWarnings("deprecation")
    public void openMainMenu(Player player) {
        Inventory inv = createGui(new HubHolder(), 27, ColorUtil.color("&8Что настраиваем?"));
        Item filler = createButton("minecraft:gray_stained_glass_pane", "&7", List.of());
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, filler);
        }
        inv.setItem(4, createButton(
                "minecraft:book",
                "&f&lНастройка ивентов",
                List.of(
                        "&7Два разных меню — не путай.",
                        "&eЛут &7— какие предметы падают.",
                        "&eШансы &7— проценты и редкость."
                )
        ));
        inv.setItem(11, createButton(
                "minecraft:chest",
                "&a&lНастройка лута",
                List.of(
                        "&7Добавить предмет — клик в инвентаре.",
                        "&7Убрать — нажать на предмет в меню.",
                        "",
                        "&eНажмите, чтобы выбрать ивент"
                )
        ));
        inv.setItem(15, createButton(
                "minecraft:gold_ingot",
                "&6&lНастройка шансов",
                List.of(
                        "&7ЛКМ +5%  &8·  &7Shift / Q / ПКМ -5%",
                        "&7Shift ±1%. Редкость кисточки/удочки тут.",
                        "",
                        "&eНажмите, чтобы выбрать ивент"
                )
        ));
        openLater(player, inv);
        Pnx.play(player.getLocation(), Sound.UI_BUTTON_CLICK);
    }

    @SuppressWarnings("deprecation")
    public void openEventList(Player player, GuiKind kind) {
        boolean loot = kind == GuiKind.LOOT;
        Inventory inv = createGui(
                new MainMenuHolder(kind),
                45,
                ColorUtil.color(loot ? "&8Настройка лута" : "&8Настройка шансов")
        );
        Item filler = createButton("minecraft:gray_stained_glass_pane", "&7", List.of());
        for (int i = 0; i < 45; i++) {
            inv.setItem(i, filler);
        }
        inv.setItem(0, createButton(
                "minecraft:arrow",
                "&e« Лут или шансы",
                List.of("&7Вернуться к выбору меню")
        ));
        String action = loot ? "предметы лута" : "шансы";
        inv.setItem(9, createButton(
                "minecraft:sand",
                "&#FFD614&lПляжные Раскопки",
                List.of("&7Кисточки: " + action, "", "&eНажмите")
        ));
        inv.setItem(11, createTierSelectIcon(BrushTier.COMMON, LootCategory.EXCAVATION, kind));
        inv.setItem(13, createTierSelectIcon(BrushTier.EPIC, LootCategory.EXCAVATION, kind));
        inv.setItem(15, createTierSelectIcon(BrushTier.LEGENDARY, LootCategory.EXCAVATION, kind));

        inv.setItem(18, createButton(
                "minecraft:brewing_stand",
                "&#C850FF&lКотёл Алхимика",
                List.of("&7Реагенты: " + action, "", "&eНажмите")
        ));
        inv.setItem(20, createTierSelectIcon(BrushTier.COMMON, LootCategory.CAULDRON, kind));
        inv.setItem(22, createTierSelectIcon(BrushTier.EPIC, LootCategory.CAULDRON, kind));
        inv.setItem(24, createTierSelectIcon(BrushTier.LEGENDARY, LootCategory.CAULDRON, kind));

        inv.setItem(27, createButton(
                "minecraft:anvil",
                "&#FFB81C&lШахта Древних (0 ~ 0)",
                List.of("&7Жеоды: " + action, "", "&eНажмите")
        ));
        inv.setItem(29, createTierSelectIcon(BrushTier.COMMON, LootCategory.MINE, kind));
        inv.setItem(31, createTierSelectIcon(BrushTier.EPIC, LootCategory.MINE, kind));
        inv.setItem(33, createTierSelectIcon(BrushTier.LEGENDARY, LootCategory.MINE, kind));

        inv.setItem(36, createButton(
                "minecraft:red_shulker_box",
                "&c&lНовый год",
                List.of("&7Подарки-шалкеры по редкости", "", "&eНажмите")
        ));
        inv.setItem(38, createButton(
                "minecraft:hopper",
                "&f&lШкибиди Туалет",
                List.of("&7" + (loot ? "Предметы с туалетов" : "Шансы предметов"), "", "&eНажмите")
        ));
        inv.setItem(40, createButton(
                "minecraft:magma_block",
                "&#7DF9FF&lГейзер",
                List.of("&7Лут жерла по редкости", "", "&eНажмите")
        ));
        inv.setItem(42, createButton(
                "minecraft:golden_helmet",
                "&e&lРоналду SIUU",
                List.of("&7" + (loot ? "Предметы CR7" : "Шансы предметов"), "", "&eНажмите")
        ));
        inv.setItem(44, createButton(
                "minecraft:fishing_rod",
                "&b&lРыбалка",
                List.of("&7Удочки: " + action, "", "&eНажмите")
        ));
        openLater(player, inv);
        Pnx.play(player.getLocation(), Sound.UI_BUTTON_CLICK);
    }

    public void openMineMenu(Player player) {
        openMineMenu(player, GuiKind.LOOT);
    }

    public void openCauldronMenu(Player player) {
        openCauldronMenu(player, GuiKind.LOOT);
    }

    public void openExcavationMenu(Player player) {
        openExcavationMenu(player, GuiKind.LOOT);
    }

    public void openFishingMenu(Player player) {
        openFishingMenu(player, GuiKind.LOOT);
    }

    @SuppressWarnings("deprecation")
    public void openMineMenu(Player player, GuiKind kind) {
        openCategoryMenu(player, LootCategory.MINE, kind, "minecraft:anvil", "minecraft:orange_stained_glass_pane",
                "&#FFB81C&lШахта Древних", "&8Шахта Древних",
                List.of("&7Постоянный ивент на &f0 ~ 0&7.", "&7Кузнец отдаёт лут за жеоды."));
    }

    @SuppressWarnings("deprecation")
    public void openCauldronMenu(Player player, GuiKind kind) {
        openCategoryMenu(player, LootCategory.CAULDRON, kind, "minecraft:cauldron", "minecraft:purple_stained_glass_pane",
                "&#C850FF&lКотёл Алхимика", "&8Котёл Алхимика",
                List.of("&7Награды за реагенты редкости."));
    }

    @SuppressWarnings("deprecation")
    public void openExcavationMenu(Player player, GuiKind kind) {
        openCategoryMenu(player, LootCategory.EXCAVATION, kind, "minecraft:sand", "minecraft:yellow_stained_glass_pane",
                "&#FFD614&lПляжные Раскопки", "&8Пляжные Раскопки",
                List.of("&7Лут с подозрительного песка."));
    }

    @SuppressWarnings("deprecation")
    public void openFishingMenu(Player player, GuiKind kind) {
        openCategoryMenu(player, LootCategory.FISHING, kind, "minecraft:fishing_rod", "minecraft:light_blue_stained_glass_pane",
                "&b&lРыбалка", "&8Рыбалка",
                List.of("&7Лут удочек трёх редкостей."));
    }

    @SuppressWarnings("deprecation")
    private void openCategoryMenu(Player player, LootCategory category, GuiKind kind, String icon, String borderMat,
                                  String title, String invTitle, List<String> extraLore) {
        boolean loot = kind == GuiKind.LOOT;
        Inventory inv = createGui(
                new EventMenuHolder(category, kind),
                27,
                ColorUtil.color((loot ? "&8Лут: " : "&8Шансы: ") + invTitle.replace("&8", ""))
        );
        Item border = createButton(borderMat, "&8", List.of());
        Item filler = createButton("minecraft:gray_stained_glass_pane", "&7", List.of());
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, (i < 9 || i >= 18) ? border : filler);
        }
        List<String> lore = new ArrayList<>(extraLore);
        lore.add("");
        lore.add(loot ? "&fРежим: &aпредметы лута" : "&fРежим: &6шансы");
        lore.add("&fВыберите редкость ниже");
        inv.setItem(4, createButton(icon, title, lore));
        inv.setItem(11, createTierSelectIcon(BrushTier.COMMON, category, kind));
        inv.setItem(13, createTierSelectIcon(BrushTier.EPIC, category, kind));
        inv.setItem(15, createTierSelectIcon(BrushTier.LEGENDARY, category, kind));
        inv.setItem(18, createButton("minecraft:arrow", "&e« К списку ивентов", List.of("&7Тот же режим")));
        inv.setItem(22, createButton(
                loot ? "minecraft:gold_ingot" : "minecraft:chest",
                loot ? "&6Перейти к шансам" : "&aПерейти к луту",
                List.of("&7Другое меню этого ивента")
        ));
        inv.setItem(26, createButton("minecraft:barrier", "&cЗакрыть", List.of("&7Закрыть меню")));
        openLater(player, inv);
        Pnx.play(player.getLocation(), Sound.UI_BUTTON_CLICK);
    }

    @SuppressWarnings("deprecation")
    public void openGeyserMenu(Player player, GuiKind kind) {
        boolean loot = kind == GuiKind.LOOT;
        Inventory inv = createGui(
                new WindMenuHolder(kind),
                27,
                ColorUtil.color(loot ? "&8Лут: Гейзер" : "&8Шансы: Гейзер")
        );
        Item filler = createButton("minecraft:gray_stained_glass_pane", "&7", List.of());
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, filler);
        }
        inv.setItem(4, createButton(
                "minecraft:magma_block",
                "&#7DF9FF&lГейзер — " + (loot ? "лут" : "шансы"),
                List.of(
                        "&7Одна редкость на весь ивент.",
                        "&7Пулы: обычный / редкий / эпик / легенда.",
                        "",
                        "&eВыберите пул"
                )
        ));
        inv.setItem(10, createButton("minecraft:iron_ingot", "&fОбычный пул", List.of("&7wind.loot.common")));
        inv.setItem(12, createButton("minecraft:lapis_lazuli", "&9Редкий пул", List.of("&7wind.loot.rare")));
        inv.setItem(14, createButton("minecraft:amethyst_shard", "&dЭпический пул", List.of("&7wind.loot.epic")));
        inv.setItem(16, createButton("minecraft:gold_ingot", "&6Легендарный пул", List.of("&7wind.loot.legendary")));
        inv.setItem(18, createButton("minecraft:arrow", "&e« К списку ивентов", List.of("&7Тот же режим")));
        inv.setItem(22, createButton(
                loot ? "minecraft:gold_ingot" : "minecraft:chest",
                loot ? "&6Перейти к шансам" : "&aПерейти к луту",
                List.of("&7Другое меню гейзера")
        ));
        openLater(player, inv);
    }

    @SuppressWarnings("deprecation")
    public void openNewyearMenu(Player player, GuiKind kind) {
        boolean loot = kind == GuiKind.LOOT;
        Inventory inv = createGui(
                new NewyearMenuHolder(kind),
                27,
                ColorUtil.color(loot ? "&8Лут: Новый год" : "&8Шансы: Новый год")
        );
        Item filler = createButton("minecraft:gray_stained_glass_pane", "&7", List.of());
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, filler);
        }
        inv.setItem(4, createButton(
                "minecraft:red_shulker_box",
                "&c&lНовый год — " + (loot ? "лут" : "шансы"),
                List.of("&7Цвет шалкера = редкость подарка.", "&eВыберите пул")
        ));
        inv.setItem(10, createButton("minecraft:white_shulker_box", "&fОбычный", List.of("&7newyear.loot.common")));
        inv.setItem(12, createButton("minecraft:light_blue_shulker_box", "&9Редкий", List.of("&7newyear.loot.rare")));
        inv.setItem(14, createButton("minecraft:magenta_shulker_box", "&dЭпический", List.of("&7newyear.loot.epic")));
        inv.setItem(16, createButton("minecraft:red_shulker_box", "&6Легендарный", List.of("&7newyear.loot.legendary")));
        inv.setItem(18, createButton("minecraft:arrow", "&e« К списку ивентов", List.of("&7Тот же режим")));
        inv.setItem(22, createButton(
                loot ? "minecraft:gold_ingot" : "minecraft:chest",
                loot ? "&6Перейти к шансам" : "&aПерейти к луту",
                List.of("&7Другое меню")
        ));
        openLater(player, inv);
    }

    @SuppressWarnings("deprecation")
    public void openFlatLootMenu(Player player, String path, String title, String icon, boolean yamlList) {
        openFlatLootMenu(player, path, title, icon, yamlList, GuiKind.LOOT);
    }

    @SuppressWarnings("deprecation")
    public void openFlatLootMenu(Player player, String path, String title, String icon, boolean yamlList, GuiKind kind) {
        openFlatLootMenu(player, path, title, icon, yamlList, kind, 0);
    }

    @SuppressWarnings("deprecation")
    public void openFlatLootMenu(Player player, String path, String title, String icon, boolean yamlList, GuiKind kind, int page) {
        boolean loot = kind == GuiKind.LOOT;
        List<FlatLootEntry> preview = readFlatLoot(new FlatLootHolder(path, title, icon, yamlList, kind, 0));
        int pages = Math.max(1, (preview.size() + VanillaEventLoot.PAGE_SIZE - 1) / VanillaEventLoot.PAGE_SIZE);
        int safePage = Math.max(0, Math.min(page, pages - 1));
        FlatLootHolder holder = new FlatLootHolder(path, title, icon, yamlList, kind, safePage);
        Inventory inv = createGui(
                holder,
                54,
                ColorUtil.color((loot ? "&8Лут: " : "&8Шансы: ") + title)
        );
        Item border = createButton("minecraft:purple_stained_glass_pane", "&5", List.of());
        Item filler = createButton("minecraft:gray_stained_glass_pane", "&7", List.of());
        for (int i = 0; i < 54; i++) {
            inv.setItem(i, (i < 9 || i >= 45) ? border : filler);
        }
        if (loot) {
            inv.setItem(4, createButton(icon, "&a&l" + title + " — предметы", List.of(
                    "&7Клик в инвентаре — добавить.",
                    "&7Нажмите на предмет в меню — удалить.",
                    "&7Шансы правятся в другом меню."
            )));
        } else {
            inv.setItem(4, createButton(icon, "&6&l" + title + " — шансы", List.of(
                    "&7ЛКМ +5%   Shift / Q / ПКМ -5%",
                    "&7Предметы не добавляются здесь."
            )));
        }

        List<FlatLootEntry> entries = readFlatLoot(holder);
        holder.keys.clear();
        for (FlatLootEntry e : entries) {
            holder.keys.add(e.key);
        }
        int from = safePage * VanillaEventLoot.PAGE_SIZE;
        int to = Math.min(from + VanillaEventLoot.PAGE_SIZE, entries.size());
        for (int i = from; i < to; i++) {
            FlatLootEntry e = entries.get(i);
            Item item = e.stack() != null && !e.stack().getType().isAir()
                    ? e.stack().clone()
                    : Pnx.item(e.material == null ? "minecraft:stone" : e.material);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                List<String> lore = meta.hasLore() && meta.getLore() != null
                        ? new ArrayList<>(meta.getLore())
                        : new ArrayList<>();
                lore.add(ColorUtil.color("&8------------------------"));
                lore.add(ColorUtil.color("&fШанс: &#34D711" + (int) e.chance + "%"));
                lore.add(ColorUtil.color("&7Кол-во: &f" + e.min + "&7–&f" + e.max));
                if (loot) {
                    lore.add(ColorUtil.color("&cНажмите, чтобы удалить"));
                } else {
                    lore.add(ColorUtil.color("&7ЛКМ +5%"));
                    lore.add(ColorUtil.color("&7Shift / Q / ПКМ -5%"));
                }
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inv.setItem(9 + (i - from), item);
        }
        inv.setItem(45, createButton("minecraft:arrow", "&e« Назад", List.of("&7К списку ивентов")));
        if (safePage > 0) {
            inv.setItem(48, createButton("minecraft:arrow", "&e« Страница " + safePage, List.of("&7Предыдущие предметы")));
        }
        if (safePage < pages - 1) {
            inv.setItem(50, createButton("minecraft:arrow", "&eСтраница " + (safePage + 2) + " »", List.of("&7Следующие предметы")));
        }
        inv.setItem(49, createButton(
                loot ? "minecraft:gold_ingot" : "minecraft:chest",
                loot ? "&6К шансам" : "&aК предметам",
                List.of("&7Другое меню этой таблицы")
        ));
        inv.setItem(53, createButton("minecraft:barrier", "&cЗакрыть", List.of("&7Закрыть меню")));
        openLater(player, inv);
        Pnx.play(player.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN);
    }

    private record FlatLootEntry(String key, String material, Item stack, int min, int max, double chance) {
    }

    @SuppressWarnings("unchecked")
    private Item readStoredItem(Object raw) {
        if (raw instanceof Item stack && !stack.getType().isAir()) {
            return stack.clone();
        }
        if (raw instanceof Map<?, ?> map) {
            try {
                Item stack = Item.deserialize((Map<String, Object>) map);
                if (stack != null && !stack.getType().isAir()) {
                    return stack;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private List<FlatLootEntry> readFlatLoot(FlatLootHolder holder) {
        List<FlatLootEntry> out = new ArrayList<>();
        if (holder.yamlList) {
            List<Map<?, ?>> lootList = plugin.getConfig().getMapList(holder.path);
            for (int i = 0; i < lootList.size(); i++) {
                Map<?, ?> entry = lootList.get(i);
                String matName = String.valueOf(entry.get("material"));
                String mat = String.matchMaterial(matName);
                if (mat == null || mat.isAir()) {
                    mat = "minecraft:stone";
                }
                double chance = entry.get("chance") instanceof Number n ? n.doubleValue() : 25.0;
                int min = entry.get("min") instanceof Number n ? n.intValue() : 1;
                int max = entry.get("max") instanceof Number n ? n.intValue() : min;
                Item custom = readStoredItem(entry.get("item"));
                if (custom != null) {
                    mat = custom.getType();
                }
                out.add(new FlatLootEntry(String.valueOf(i), mat, custom, min, max, chance));
            }
            return out;
        }
        ConfigSection sec = plugin.getConfig().getSection(holder.path);
        if (sec == null) {
            return out;
        }
        for (String key : sec.getKeys(false)) {
            ConfigSection item = sec.getSection(key);
            if (item == null) {
                continue;
            }
            Item custom = item.getItem("item");
            if (custom == null || custom.getType().isAir()) {
                custom = readStoredItem(item.get("item"));
            }
            String mat = custom != null && !custom.getType().isAir()
                    ? custom.getType()
                    : String.matchMaterial(item.getString("material", "STONE"));
            if (mat == null || mat.isAir()) {
                mat = "minecraft:stone";
            }
            out.add(new FlatLootEntry(
                    key,
                    mat,
                    custom,
                    Math.max(1, item.getInt("min", 1)),
                    Math.max(1, item.getInt("max", 1)),
                    item.getDouble("chance", 25.0)
            ));
        }
        return out;
    }

    private void handleFlatLootClick(InventoryClickEvent event, Player player, FlatLootHolder holder, int index) {
        List<FlatLootEntry> entries = readFlatLoot(holder);
        if (index < 0 || index >= entries.size()) {
            return;
        }
        FlatLootEntry entry = entries.get(index);
        if (holder.kind == GuiKind.LOOT) {
            removeFlatLoot(holder, index, entry.key);
            player.sendMessage(ColorUtil.color("&cУдалён предмет из лута «" + holder.title + "»."));
            Pnx.play(player.getLocation(), Sound.BLOCK_STONE_BREAK);
            openFlatLootMenu(player, holder.path, holder.title, holder.icon, holder.yamlList, holder.kind, holder.page);
            return;
        }
        double chance = entry.chance;
        boolean down = isChanceDown(event);
        if (down) {
            chance = Math.max(0, chance - 5.0);
        } else {
            chance = Math.min(100, chance + 5.0);
        }
        setFlatLootChance(holder, index, entry.key, chance);
        player.sendMessage(ColorUtil.color("&eШанс: " + (int) chance + "%"));
        Pnx.play(player.getLocation(), Sound.UI_BUTTON_CLICK);
        openFlatLootMenu(player, holder.path, holder.title, holder.icon, holder.yamlList, holder.kind, holder.page);
    }

    @SuppressWarnings("unchecked")
    private void setFlatLootChance(FlatLootHolder holder, int index, String key, double chance) {
        if (holder.yamlList) {
            List<Map<?, ?>> lootList = plugin.getConfig().getMapList(holder.path);
            if (index >= 0 && index < lootList.size()) {
                ((Map<String, Object>) lootList.get(index)).put("chance", chance);
                plugin.getConfig().set(holder.path, lootList);
            }
        } else {
            plugin.getConfig().set(holder.path + "." + key + ".chance", chance);
        }
        plugin.saveConfig();
        plugin.getPluginConfig().reload();
    }

    @SuppressWarnings("unchecked")
    private void removeFlatLoot(FlatLootHolder holder, int index, String key) {
        if (holder.yamlList) {
            List<Map<?, ?>> lootList = plugin.getConfig().getMapList(holder.path);
            if (index >= 0 && index < lootList.size()) {
                lootList.remove(index);
                plugin.getConfig().set(holder.path, lootList);
            }
        } else {
            plugin.getConfig().set(holder.path + "." + key, null);
        }
        plugin.saveConfig();
        plugin.getPluginConfig().reload();
    }

    private void addFlatLoot(Player player, FlatLootHolder holder, Item clickedItem) {
        if (holder.yamlList) {
            List<Map<?, ?>> lootList = plugin.getConfig().getMapList(holder.path);
            if (lootList.size() >= VanillaEventLoot.MAX_SLOTS) {
                player.sendMessage(ColorUtil.color("&e┠ &cСписок лута заполнен (максимум " + VanillaEventLoot.MAX_SLOTS + " слотов)."));
                return;
            }
            Map<String, Object> newEntry = new HashMap<>();
            Item stored = clickedItem.clone();
            stored.setCount(1);
            newEntry.put("item", stored);
            newEntry.put("material", clickedItem.getId());
            newEntry.put("min", Math.max(1, clickedItem.getCount()));
            newEntry.put("max", Math.max(1, clickedItem.getCount()));
            newEntry.put("chance", 25.0);
            lootList.add(newEntry);
            plugin.getConfig().set(holder.path, lootList);
        } else {
            ConfigSection sec = plugin.getConfig().getSection(holder.path);
            if (sec != null && sec.getKeys(false).size() >= VanillaEventLoot.MAX_SLOTS) {
                player.sendMessage(ColorUtil.color("&e┠ &cСписок лута заполнен (максимум " + VanillaEventLoot.MAX_SLOTS + " слотов)."));
                return;
            }
            String key = "gui_" + Integer.toHexString((int) System.nanoTime());
            Item stored = clickedItem.clone();
            stored.setCount(1);
            plugin.getConfig().set(holder.path + "." + key + ".item", stored);
            plugin.getConfig().set(holder.path + "." + key + ".material", clickedItem.getId());
            plugin.getConfig().set(holder.path + "." + key + ".min", Math.max(1, clickedItem.getCount()));
            plugin.getConfig().set(holder.path + "." + key + ".max", Math.max(1, clickedItem.getCount()));
            plugin.getConfig().set(holder.path + "." + key + ".chance", 25.0);
        }
        plugin.saveConfig();
        plugin.getPluginConfig().reload();
        Pnx.play(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP);
        player.sendMessage(ColorUtil.color("&a# " + clickedItem.getId() + " добавлен в лут «" + holder.title + "»."));
        openFlatLootMenu(player, holder.path, holder.title, holder.icon, holder.yamlList, holder.kind, holder.page);
    }

    private Item createTierSelectIcon(BrushTier tier, LootCategory category, GuiKind kind) {
        BrushLootManager mgr = plugin.getBrushLootManager();
        double weight = mgr.getTierWeight(tier, category);
        int count = mgr.getLootEntries(tier, category).size();
        boolean loot = kind == GuiKind.LOOT;
        String click = loot ? "&eНажмите — предметы лута" : "&eНажмите — шансы";
        return switch (category) {
            case CAULDRON -> {
                String iconMat = switch (tier) {
                    case COMMON -> "minecraft:slime_ball";
                    case EPIC -> "minecraft:amethyst_shard";
                    case LEGENDARY -> "minecraft:blaze_powder";
                };
                yield createButton(iconMat, mgr.getReagentDisplayName(tier), List.of(
                        "&7Ивент: &dКотёл Алхимика",
                        "&7Предметов: &e" + count,
                        "&7Шанс реагента: &#34D711" + weight + "%",
                        "",
                        click
                ));
            }
            case MINE -> {
                String iconMat = switch (tier) {
                    case COMMON -> "minecraft:quartz";
                    case EPIC -> {
                        String echo = String.matchMaterial("ECHO_SHARD");
                        yield echo != null ? echo : "minecraft:prismarine_shard";
                    }
                    case LEGENDARY -> "minecraft:magma_cream";
                };
                yield createButton(iconMat, mgr.getGeodeDisplayName(tier), List.of(
                        "&7Ивент: &#FFB81CШахта Древних",
                        "&7Предметов: &e" + count,
                        "&7Шанс жеоды: &#34D711" + weight + "%",
                        "",
                        click
                ));
            }
            case FISHING -> createButton("minecraft:fishing_rod", mgr.getFishingRodTitle(tier), List.of(
                    "&7Ивент: &bРыбалка",
                    "&7Предметов: &e" + count,
                    "&7Шанс удочки: &#34D711" + weight + "%",
                    "",
                    click
            ));
            case EXCAVATION -> {
                String iconMat = String.matchMaterial("BRUSH");
                if (iconMat == null) {
                    iconMat = "minecraft:feather";
                }
                yield createButton(iconMat, tier.getItemTitle(), List.of(
                        "&7Ивент: &eПляжные Раскопки",
                        "&7Предметов: &e" + count,
                        "&7Шанс кисточки: &#34D711" + weight + "%",
                        "",
                        click
                ));
            }
        };
    }

    public void openTierMenu(Player player, BrushTier tier) {
        openTierMenu(player, tier, LootCategory.EXCAVATION, GuiKind.LOOT);
    }

    public void openTierMenu(Player player, BrushTier tier, boolean cauldron) {
        openTierMenu(player, tier, cauldron ? LootCategory.CAULDRON : LootCategory.EXCAVATION, GuiKind.LOOT);
    }

    public void openTierMenu(Player player, BrushTier tier, LootCategory category) {
        openTierMenu(player, tier, category, GuiKind.LOOT);
    }

    @SuppressWarnings("deprecation")
    public void openTierMenu(Player player, BrushTier tier, LootCategory category, GuiKind kind) {
        openTierMenu(player, tier, category, kind, 0);
    }

    @SuppressWarnings("deprecation")
    public void openTierMenu(Player player, BrushTier tier, LootCategory category, GuiKind kind, int page) {
        BrushLootManager mgr = plugin.getBrushLootManager();
        String titleLabel = mgr.getCategoryItemTitle(tier, category);
        boolean loot = kind == GuiKind.LOOT;
        List<BrushLootManager.BrushLootEntry> entries = mgr.getLootEntries(tier, category);
        int pages = Math.max(1, (entries.size() + VanillaEventLoot.PAGE_SIZE - 1) / VanillaEventLoot.PAGE_SIZE);
        int safePage = Math.max(0, Math.min(page, pages - 1));
        Inventory inv = createGui(
                new TierMenuHolder(tier, category, kind, safePage),
                54,
                ColorUtil.color((loot ? "&8Лут: " : "&8Шансы: ") + titleLabel)
        );

        int from = safePage * VanillaEventLoot.PAGE_SIZE;
        int to = Math.min(from + VanillaEventLoot.PAGE_SIZE, entries.size());
        for (int i = from; i < to; i++) {
            BrushLootManager.BrushLootEntry entry = entries.get(i);
            Item display = entry.item().clone();
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                List<String> lore = meta.hasLore() && meta.getLore() != null
                        ? new ArrayList<>(meta.getLore())
                        : new ArrayList<>();
                lore.add(ColorUtil.color("&8------------------------"));
                lore.add(ColorUtil.color("&fШанс: &#34D711" + entry.chance() + "%"));
                if (loot) {
                    lore.add(ColorUtil.color("&cНажмите, чтобы удалить"));
                } else {
                    lore.add(ColorUtil.color("&7ЛКМ +5%"));
                    lore.add(ColorUtil.color("&7Shift / Q / ПКМ -5%"));
                }
                meta.setLore(lore);
                display.setItemMeta(meta);
            }
            inv.setItem(i - from, display);
        }

        Item sep = createButton("minecraft:black_stained_glass_pane", "&8", List.of());
        for (int i = 36; i < 54; i++) {
            inv.setItem(i, sep);
        }

        String backTitle = switch (category) {
            case EXCAVATION -> "Пляжных Раскопок";
            case CAULDRON -> "Котла Алхимика";
            case MINE -> "Шахты Древних";
            case FISHING -> "Рыбалки";
        };
        inv.setItem(45, createButton(
                "minecraft:arrow",
                "&e« Назад в меню " + backTitle,
                List.of("&7ЛКМ — меню ивента", "&7ПКМ — выбор лут/шансы")
        ));

        double weight = mgr.getTierWeight(tier, category);
        String itemKind = switch (category) {
            case EXCAVATION -> "кисточки";
            case CAULDRON -> "реагента";
            case MINE -> "жеоды";
            case FISHING -> "удочки";
        };

        if (loot) {
            inv.setItem(49, createButton(
                    "minecraft:gold_ingot",
                    "&6К шансам этой редкости",
                    List.of("&7Проценты предметов и вес " + itemKind)
            ));
            inv.setItem(52, createButton(
                    "minecraft:red_wool",
                    "&4Очистить весь лут этой редкости",
                    List.of("&cНажмите, чтобы очистить")
            ));
            inv.setItem(53, createButton(
                    "minecraft:emerald",
                    "&aКак добавить предмет?",
                    List.of(
                            "&fНажмите предмет в своём инвентаре.",
                            "&7Шанс по умолчанию 25% — правьте в меню шансов."
                    )
            ));
        } else {
            inv.setItem(47, createButton(
                    "minecraft:red_stained_glass_pane",
                    "&cВес " + itemKind + " -5%",
                    List.of("&7Сейчас: &e" + weight + "%")
            ));
            inv.setItem(48, createButton(
                    "minecraft:paper",
                    titleLabel,
                    List.of("&7Вес появления: &#34D711" + weight + "%", "&7Это шанс самой " + itemKind + ".")
            ));
            inv.setItem(49, createButton(
                    "minecraft:lime_stained_glass_pane",
                    "&aВес " + itemKind + " +5%",
                    List.of("&7Сейчас: &e" + weight + "%")
            ));
            inv.setItem(53, createButton(
                    "minecraft:chest",
                    "&aК предметам этой редкости",
                    List.of("&7Добавить / убрать лут")
            ));
        }
        if (safePage > 0) {
            inv.setItem(46, createButton("minecraft:arrow", "&e« Страница " + safePage, List.of("&7Предыдущие предметы")));
        }
        if (safePage < pages - 1) {
            inv.setItem(51, createButton("minecraft:arrow", "&eСтраница " + (safePage + 2) + " »", List.of("&7Следующие предметы")));
        }

        openLater(player, inv);
    }

    public boolean handleInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return false;
        }
        Inventory top = event.getView().getTopInventory();
        InventoryHolder holder = top.getHolder();

        if (holder instanceof HubHolder) {
            event.setCancelled(true);
            if (!isTopClick(event, top)) {
                return true;
            }
            if (event.getRawSlot() == 11) {
                openEventList(player, GuiKind.LOOT);
            } else if (event.getRawSlot() == 15) {
                openEventList(player, GuiKind.CHANCES);
            }
            return true;
        }

        if (holder instanceof MainMenuHolder mainHolder) {
            event.setCancelled(true);
            if (!isTopClick(event, top)) {
                return true;
            }
            GuiKind kind = mainHolder.getKind();
            int slot = event.getRawSlot();
            switch (slot) {
                case 0 -> openMainMenu(player);
                case 9 -> openExcavationMenu(player, kind);
                case 11 -> openTierMenu(player, BrushTier.COMMON, LootCategory.EXCAVATION, kind);
                case 13 -> openTierMenu(player, BrushTier.EPIC, LootCategory.EXCAVATION, kind);
                case 15 -> openTierMenu(player, BrushTier.LEGENDARY, LootCategory.EXCAVATION, kind);
                case 18 -> openCauldronMenu(player, kind);
                case 20 -> openTierMenu(player, BrushTier.COMMON, LootCategory.CAULDRON, kind);
                case 22 -> openTierMenu(player, BrushTier.EPIC, LootCategory.CAULDRON, kind);
                case 24 -> openTierMenu(player, BrushTier.LEGENDARY, LootCategory.CAULDRON, kind);
                case 27 -> openMineMenu(player, kind);
                case 29 -> openTierMenu(player, BrushTier.COMMON, LootCategory.MINE, kind);
                case 31 -> openTierMenu(player, BrushTier.EPIC, LootCategory.MINE, kind);
                case 33 -> openTierMenu(player, BrushTier.LEGENDARY, LootCategory.MINE, kind);
                case 36 -> openNewyearMenu(player, kind);
                case 38 -> openFlatLootMenu(player, "skibidi.loot", "Шкибиди Туалет", "minecraft:hopper", false, kind);
                case 40 -> openGeyserMenu(player, kind);
                case 42 -> openFlatLootMenu(player, "ronaldo.loot", "Роналду SIUU", "minecraft:golden_helmet", false, kind);
                case 44 -> openFishingMenu(player, kind);
                default -> {
                }
            }
            return true;
        }

        if (holder instanceof WindMenuHolder windHolder) {
            event.setCancelled(true);
            if (!isTopClick(event, top)) {
                return true;
            }
            GuiKind kind = windHolder.getKind();
            int slot = event.getRawSlot();
            if (slot == 18) {
                openEventList(player, kind);
                return true;
            }
            if (slot == 22) {
                openGeyserMenu(player, kind == GuiKind.LOOT ? GuiKind.CHANCES : GuiKind.LOOT);
                return true;
            }
            String path = switch (slot) {
                case 10 -> "wind.loot.common";
                case 12 -> "wind.loot.rare";
                case 14 -> "wind.loot.epic";
                case 16 -> "wind.loot.legendary";
                default -> null;
            };
            String title = switch (slot) {
                case 10 -> "Гейзер · обычный";
                case 12 -> "Гейзер · редкий";
                case 14 -> "Гейзер · эпик";
                case 16 -> "Гейзер · легенда";
                default -> null;
            };
            if (path != null) {
                openFlatLootMenu(player, path, title, "minecraft:magma_block", false, kind);
            }
            return true;
        }

        if (holder instanceof NewyearMenuHolder nyHolder) {
            event.setCancelled(true);
            if (!isTopClick(event, top)) {
                return true;
            }
            GuiKind kind = nyHolder.getKind();
            int slot = event.getRawSlot();
            if (slot == 18) {
                openEventList(player, kind);
                return true;
            }
            if (slot == 22) {
                openNewyearMenu(player, kind == GuiKind.LOOT ? GuiKind.CHANCES : GuiKind.LOOT);
                return true;
            }
            String path = switch (slot) {
                case 10 -> "newyear.loot.common";
                case 12 -> "newyear.loot.rare";
                case 14 -> "newyear.loot.epic";
                case 16 -> "newyear.loot.legendary";
                default -> null;
            };
            String title = switch (slot) {
                case 10 -> "Новый год · обычный";
                case 12 -> "Новый год · редкий";
                case 14 -> "Новый год · эпик";
                case 16 -> "Новый год · легенда";
                default -> null;
            };
            String icon = switch (slot) {
                case 10 -> "minecraft:white_shulker_box";
                case 12 -> "minecraft:light_blue_shulker_box";
                case 14 -> "minecraft:magenta_shulker_box";
                case 16 -> "minecraft:red_shulker_box";
                default -> "minecraft:shulker_box";
            };
            if (path != null) {
                openFlatLootMenu(player, path, title, icon, false, kind);
            }
            return true;
        }

        if (holder instanceof FlatLootHolder flatHolder) {
            event.setCancelled(true);
            if (!isTopClick(event, top)) {
                if (flatHolder.kind == GuiKind.LOOT) {
                    Item clickedItem = event.getCurrentItem();
                    if (clickedItem == null || clickedItem.getType().isAir()) {
                        return true;
                    }
                    if (plugin.getBrushLootManager().getBrushTier(clickedItem) != null) {
                        player.sendMessage(ColorUtil.color("&e┠ &cСам предмет ивента нельзя добавить в лут."));
                        return true;
                    }
                    addFlatLoot(player, flatHolder, clickedItem);
                }
                return true;
            }
            int slot = event.getRawSlot();
            if (slot == 45) {
                if (flatHolder.path.startsWith("wind.loot.")) {
                    openGeyserMenu(player, flatHolder.kind);
                } else if (flatHolder.path.startsWith("newyear.loot.")) {
                    openNewyearMenu(player, flatHolder.kind);
                } else {
                    openEventList(player, flatHolder.kind);
                }
                return true;
            }
            if (slot == 48) {
                openFlatLootMenu(player, flatHolder.path, flatHolder.title, flatHolder.icon, flatHolder.yamlList,
                        flatHolder.kind, flatHolder.page - 1);
                return true;
            }
            if (slot == 50) {
                openFlatLootMenu(player, flatHolder.path, flatHolder.title, flatHolder.icon, flatHolder.yamlList,
                        flatHolder.kind, flatHolder.page + 1);
                return true;
            }
            if (slot == 49) {
                openFlatLootMenu(player, flatHolder.path, flatHolder.title, flatHolder.icon, flatHolder.yamlList,
                        flatHolder.kind == GuiKind.LOOT ? GuiKind.CHANCES : GuiKind.LOOT, flatHolder.page);
                return true;
            }
            if (slot == 53) {
                return true;
            }
            if (slot >= 9 && slot <= 44) {
                handleFlatLootClick(event, player, flatHolder, flatHolder.page * VanillaEventLoot.PAGE_SIZE + (slot - 9));
            }
            return true;
        }

        if (holder instanceof EventMenuHolder eventHolder) {
            event.setCancelled(true);
            if (!isTopClick(event, top)) {
                return true;
            }
            LootCategory category = eventHolder.getCategory();
            GuiKind kind = eventHolder.getKind();
            int slot = event.getRawSlot();
            switch (slot) {
                case 11 -> openTierMenu(player, BrushTier.COMMON, category, kind);
                case 13 -> openTierMenu(player, BrushTier.EPIC, category, kind);
                case 15 -> openTierMenu(player, BrushTier.LEGENDARY, category, kind);
                case 18 -> openEventList(player, kind);
                case 22 -> openCategoryByKind(player, category, kind == GuiKind.LOOT ? GuiKind.CHANCES : GuiKind.LOOT);
                default -> {
                }
            }
            return true;
        }

        if (holder instanceof TierMenuHolder tierHolder) {
            event.setCancelled(true);
            BrushTier tier = tierHolder.getTier();
            LootCategory category = tierHolder.getCategory();
            GuiKind kind = tierHolder.getKind();
            BrushLootManager mgr = plugin.getBrushLootManager();

            if (!isTopClick(event, top)) {
                if (kind != GuiKind.LOOT) {
                    return true;
                }
                Item clickedItem = event.getCurrentItem();
                if (clickedItem == null || clickedItem.getType().isAir()) {
                    return true;
                }
                if (mgr.getBrushTier(clickedItem) != null) {
                    player.sendMessage(ColorUtil.color("&e┠ &cСам предмет ивента нельзя добавить в лут."));
                    return true;
                }
                if (mgr.getLootEntries(tier, category).size() >= VanillaEventLoot.MAX_SLOTS) {
                    player.sendMessage(ColorUtil.color("&e┠ &cСписок лута заполнен (максимум " + VanillaEventLoot.MAX_SLOTS + " слотов)."));
                    return true;
                }
                mgr.addLootItem(tier, clickedItem.clone(), 25.0, category);
                Pnx.play(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP);
                openTierMenu(player, tier, category, kind, tierHolder.getPage());
                return true;
            }

            int slot = event.getRawSlot();
            int page = tierHolder.getPage();
            if (slot == 45) {
                if (event.getClick() == ClickType.RIGHT) {
                    openMainMenu(player);
                } else {
                    openCategoryByKind(player, category, kind);
                }
                return true;
            }
            if (slot == 46) {
                openTierMenu(player, tier, category, kind, page - 1);
                return true;
            }
            if (slot == 51) {
                openTierMenu(player, tier, category, kind, page + 1);
                return true;
            }
            if (kind == GuiKind.LOOT) {
                if (slot == 49) {
                    openTierMenu(player, tier, category, GuiKind.CHANCES, page);
                    return true;
                }
                if (slot == 52) {
                    mgr.clearLoot(tier, category);
                    Pnx.play(player.getLocation(), Sound.ENTITY_GENERIC_EXPLODE);
                    player.sendMessage(ColorUtil.color("&cЛут этой редкости очищен."));
                    openTierMenu(player, tier, category, kind, 0);
                    return true;
                }
            } else {
                if (slot == 47) {
                    mgr.setTierWeight(tier, mgr.getTierWeight(tier, category) - 5.0, category);
                    Pnx.play(player.getLocation(), Sound.UI_BUTTON_CLICK);
                    openTierMenu(player, tier, category, kind, page);
                    return true;
                }
                if (slot == 49) {
                    mgr.setTierWeight(tier, mgr.getTierWeight(tier, category) + 5.0, category);
                    Pnx.play(player.getLocation(), Sound.UI_BUTTON_CLICK);
                    openTierMenu(player, tier, category, kind, page);
                    return true;
                }
                if (slot == 53) {
                    openTierMenu(player, tier, category, GuiKind.LOOT, page);
                    return true;
                }
            }

            List<BrushLootManager.BrushLootEntry> entries = mgr.getLootEntries(tier, category);
            int index = page * VanillaEventLoot.PAGE_SIZE + slot;
            if (slot >= 0 && slot < VanillaEventLoot.PAGE_SIZE && index < entries.size()) {
                BrushLootManager.BrushLootEntry entry = entries.get(index);
                ClickType click = event.getClick();
                if (kind == GuiKind.LOOT) {
                    mgr.removeLootItem(tier, index + 1, category);
                    Pnx.play(player.getLocation(), Sound.ENTITY_ITEM_BREAK);
                    player.sendMessage(ColorUtil.color("&cПредмет убран из лута."));
                    openTierMenu(player, tier, category, kind, page);
                    return true;
                }
                double next = entry.chance();
                if (isChanceDown(event)) {
                    next -= 5.0;
                } else {
                    next += 5.0;
                }
                mgr.updateLootEntryChance(tier, index, next, category);
                Pnx.play(player.getLocation(), Sound.UI_BUTTON_CLICK);
                openTierMenu(player, tier, category, kind, page);
            }
            return true;
        }

        return false;
    }

    private void openCategoryByKind(Player player, LootCategory category, GuiKind kind) {
        switch (category) {
            case EXCAVATION -> openExcavationMenu(player, kind);
            case CAULDRON -> openCauldronMenu(player, kind);
            case MINE -> openMineMenu(player, kind);
            case FISHING -> openFishingMenu(player, kind);
        }
    }

    public boolean handleInventoryDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (holder instanceof HubHolder || holder instanceof MainMenuHolder || holder instanceof EventMenuHolder
                || holder instanceof TierMenuHolder || holder instanceof FlatLootHolder
                || holder instanceof WindMenuHolder || holder instanceof NewyearMenuHolder
                || holder instanceof ru.geyserevent.newyear.NewYearEventManager.GiftExchangeHolder) {
            event.setCancelled(true);
            return true;
        }
        return false;
    }

    private void openLater(Player player, Inventory inv) {
        Bukkit.getScheduler().scheduleTask(plugin, () -> {
            if (player.isOnline()) {
                player.openInventory(inv);
            }
        });
    }

    /**
     * Bedrock/Geyser часто шлёт ЛКМ вместо ПКМ. Минус: Shift, Q, F, хотбар, ПКМ.
     */
    private static boolean isChanceDown(InventoryClickEvent event) {
        ClickType click = event.getClick();
        if (click == ClickType.RIGHT
                || click == ClickType.SHIFT_RIGHT
                || click == ClickType.SHIFT_LEFT
                || click == ClickType.DROP
                || click == ClickType.CONTROL_DROP
                || click == ClickType.SWAP_OFFHAND
                || click == ClickType.NUMBER_KEY) {
            return true;
        }
        InventoryAction action = event.getAction();
        return action == InventoryAction.PICKUP_HALF
                || action == InventoryAction.PICKUP_SOME
                || action == InventoryAction.MOVE_TO_OTHER_INVENTORY
                || action == InventoryAction.DROP_ONE_SLOT
                || action == InventoryAction.DROP_ALL_SLOT
                || action == InventoryAction.HOTBAR_SWAP
                || action == InventoryAction.HOTBAR_MOVE_AND_READD;
    }

    @SuppressWarnings("deprecation")
    private Item createButton(String material, String name, List<String> loreLines) {
        Item stack = Pnx.item(material, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color(name));
            List<String> colored = new ArrayList<>();
            for (String line : loreLines) {
                colored.add(ColorUtil.color(line));
            }
            meta.setLore(colored);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            stack.setItemMeta(meta);
        }
        return stack;
    }
}
