# GeyserEvent: передача работ по переносу на PowerNukkitX

## Состояние архива

Это рабочий снимок незавершённого порта, а не готовый к установке плагин. Несмотря на обновлённые метаданные сборки, Java-часть пока не совместима с PNX.

Последняя проверка исходников: 39 Java-файлов, из них 23 всё ещё содержат Bukkit/Paper API (441 import-декларация). Главный класс `GeyserEventPlugin` по-прежнему наследуется от Bukkit `JavaPlugin`; сборка и запуск на PNX не подтверждены. В окружении, где готовился архив, отсутствовали Java и Maven.

## Что уже перенесено или адаптировано

- `pom.xml` и `build.gradle.kts` указывают на `org.powernukkitx:server:3.0.6`; зависимости Purpur/Paper, Geyser, Floodgate и PlayerPoints удалены.
- `plugin.yml` использует метаданные PNX и soft-depend на `PNXPlayerPoints`.
- `PlayerPointsHook` обращается к сервису `ru.voidpe.points.PointsService` через PNX `ServiceManager`, с резервной консольной командой.
- `BedrockService` учитывает, что PNX обслуживает Bedrock-клиентов напрямую.
- `ColorUtil` содержит реализацию на PNX `TextFormat` и векторных типах.
- Установка ресурспака переведена на `ResourcePackManager` PowerNukkitX; связанные классы больше не используют Bukkit API.
- Несколько команд переведены на PNX `CommandExecutor`/`CommandSender`.
- Удалены интеграции, специфичные для Bukkit-экосистемы: WorldGuard, DeluxeMenus, Floodgate/Geyser API и Java-клиентский resource-pack flow. Их эквиваленты или окончательное исключение из объёма нужно согласовать с владельцем проекта.
- Файл `PORTING_STATUS.md` намеренно не менялся.

## Что необходимо сделать дальше

1. Перевести точку входа на `org.powernukkitx.plugin.PluginBase`; переписать регистрацию команд, событий и задач на PNX API. Сейчас этот класс всё ещё Bukkit-класс, поэтому PNX не сможет загрузить плагин.
2. Завершить перенос оставшихся 23 Java-файлов. Основные несовместимые поверхности: Bukkit `Material`/`EntityType`/`ItemStack`/`BlockData`, Bukkit inventory/GUI, scheduler, entity spawning, block/world/location APIs и Bukkit event listeners. В частности, `PluginConfig` уже частично переведён на `Config`, но сохраняет Bukkit-типы предметов и сущностей.
3. Переписать `RiftCommand`, `RiftEventListener` и менеджеры ивентов на настоящие PNX-команды, события, сущности, инвентари и расписание. Удаление Bukkit imports само по себе недостаточно: нужно сохранить механику и корректно адаптировать типы/поведение.
4. Проверить встроенные ресурсы: в текущем дереве не найден `resourcepack/GeyserEvent-Pack.mcpack`, хотя менеджер установки ожидает этот файл. Не создавать фиктивный пак — вернуть исходный ресурс либо изменить функциональность осознанно.
5. Проверить схемы и другие ресурсы, вызываемые через `saveResource`; подтвердить, что они реально присутствуют в JAR и загружаются PNX.
6. Выполнить сборку Gradle и Maven против PNX 3.0.6, исправить ошибки API и запустить плагин на тестовом сервере. После этого проверить команды, GUI, сохранение/откат схем, спавн ивентов, выдачу наград и загрузку Bedrock resource pack.
7. Обновить `PORTING_STATUS.md` только после завершённого порта и подтверждённых сборки/запуска; до этого не отмечать проект готовым.

## Важные файлы

- `src/main/java/ru/geyserevent/GeyserEventPlugin.java` — точка входа и регистрация команд/событий.
- `src/main/java/ru/geyserevent/config/PluginConfig.java` — крупная конфигурация, частично адаптированная к PNX `Config`.
- `src/main/java/ru/geyserevent/listener/RiftEventListener.java` — Bukkit-события и защита территорий.
- `src/main/java/ru/geyserevent/event/InfernalRiftManager.java` и менеджеры в каталогах `boss`, `mine`, `excavation`, `summon`, `fishing`, `newyear`, `ronaldo`, `skibidi`, `wind`, `cauldron` — основная игровая логика, ещё требующая переноса.
- `src/main/java/ru/geyserevent/hook/PlayerPointsHook.java` и `src/main/java/ru/geyserevent/hud/PnxResourcePackInstaller.java` — примеры нативных PNX-интеграций в этом снимке.
