<div align="center">

<img src="src/main/resources/assets/jm_seedmap/icon.png" width="80" alt="">

# SeedMap Structures

**Find a place to build. Plan a route through the Nether. Follow it home.**

[Download / Скачать 1.7.1](https://github.com/Per5903/jm-seedmap/releases/tag/v1.7.1) · [Руководство на русском](docs/guide.ru.md) · [План 1.8.0](ROADMAP.md) · [Report a bug](https://github.com/Per5903/jm-seedmap/issues/new)

![A three-stop expedition with distance and direction on the HUD](docs/gallery/01-expedition-hud.png)

</div>

SeedMap uses the world seed to show structures and biomes beyond explored chunks. Open **JourneyMap** or **Xaero’s World Map** to pick a destination, or use the search screen and HUD on their own.

<details>
<summary>Быстрый старт на русском</summary>

Выбери один JAR для своей версии Minecraft из таблицы ниже. Установи Fabric Loader, положи Fabric API и SeedMap в папку `mods`. В одиночной игре сид определится автоматически. На сервере в 1.7.1 включи «Авто /seed» на вкладке «Сид» или один раз укажи известный сид. Выбор среди сохранённых профилей работает без отправки команд.

Нажми <kbd>.</kbd> для поиска, <kbd>,</kbd> для настроек или <kbd>Y</kbd> для переключения слоя структур. На полноэкранной карте нажми правой кнопкой на свободное место, чтобы начать поиск от этой точки.

</details>

## Install

Choose **one** file for your exact Minecraft Java version. Install [Fabric Loader](https://fabricmc.net/use/installer/) and [Fabric API](https://modrinth.com/mod/fabric-api) for that version, then put the mod and Fabric API in your client’s `mods` folder. Remove the older SeedMap JAR first.

| Minecraft | SeedMap | Source branch |
| :--- | :--- | :--- |
| **26.4.1** | [1.7.1 · JAR](https://github.com/Per5903/jm-seedmap/releases/download/v1.7.1/jm-seedmap-26.4.1-1.7.1.jar) | [`mc/26.4.1`](https://github.com/Per5903/jm-seedmap/tree/mc/26.4.1) |
| **26.4** | [1.7.1 · JAR](https://github.com/Per5903/jm-seedmap/releases/download/v1.7.1/jm-seedmap-26.4-1.7.1.jar) | [`mc/26.4`](https://github.com/Per5903/jm-seedmap/tree/mc/26.4) |
| **26.3** | [1.7.0 · JAR](https://github.com/Per5903/jm-seedmap/releases/download/v1.7.0/jm-seedmap-26.3-1.7.0.jar) | [`mc/26.3`](https://github.com/Per5903/jm-seedmap/tree/mc/26.3) |
| **26.2** | [1.7.0 · JAR](https://github.com/Per5903/jm-seedmap/releases/download/v1.7.0/jm-seedmap-26.2-1.7.0.jar) | [`main`](https://github.com/Per5903/jm-seedmap/tree/main) |

> **Multiplayer in 1.7.1** · Enable **Auto /seed** in the Seed tab for this server if it allows the command. Otherwise, enter a known seed once. SeedMap compares loaded biomes with saved profiles on subsequent joins. For Minecraft 26.2 and 26.3, use 1.7.0.

## On the map

| [Xaero’s World Map](https://modrinth.com/mod/xaeros-world-map) | [JourneyMap](https://modrinth.com/mod/journeymap) |
| --- | --- |
| ![Numbered expedition stops in Xaero](docs/gallery/02-xaero-world-map.png) | ![Structures over a biome layer in JourneyMap](docs/gallery/03-journeymap.png) |
| Follow numbered stops and the route between them. | Right-click a marker to navigate, save it or mark it visited. |

Press <kbd>.</kbd> to search, <kbd>Y</kbd> to toggle structures and <kbd>,</kbd> to open settings. Right-click empty terrain to search from that block. Hold <kbd>Shift</kbd> to use the map’s own menu.

### Where should I build?

Choose the biomes and structures you want nearby. Give each its own distance and decide what to require, prefer or avoid. Compare up to three sites. Check the slope only if it matters for your build.

| Village clusters | Seed report |
| --- | --- |
| ![Villages with two neighbors within 512 blocks](docs/gallery/04-village-clusters.png) | ![Nearby structures and biomes counted within 1024 blocks](docs/gallery/05-seed-report.png) |
| Find three villages within reach of one base. | See what lies within 1,024 blocks of a candidate site. |

### How far is the farm through the Nether?

Enter coordinates on either side of a portal. Compare tunnel layouts, check the remaining floor materials and turn on the automatic waypoint when you’re ready to travel.

<details>
<summary>View the tunnel planner</summary>

![Nether route comparison and floor materials](docs/gallery/06-nether-tunnels.png)

</details>

Portal coordinates use the standard 8∶1 scale. Existing portals and terrain can move the exit. Check the destination before building. Predictions can differ in older chunks and worlds with custom generation.

## Development

This branch targets SeedMap **1.8.0-dev** on Minecraft Java **26.4.1**. The download links above point to stable releases. See the [development plan](ROADMAP.md) for milestones.

Use Java 25 and run `./gradlew build` on the matching branch. The client JAR appears in `build/libs/`. For a development client with both maps, run `./gradlew runClient -Pmaps=both`.

[MIT license](LICENSE) · [Russian reference](docs/guide.ru.md) · [Release history](https://github.com/Per5903/jm-seedmap/releases)

<details>
<summary>Credits and development tools</summary>

Per5903 designed the features and drew the icon. The screenshots come from Minecraft 26.2. Generative AI was used extensively for code, tests, translations and documentation.

</details>
