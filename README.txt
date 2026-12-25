AutoWarden 1.0.0 для Minecraft 26.2 (Fabric, Java 25). Код ещё не компилировался.

СБОРКА (без установки чего-либо)
1. Создай репозиторий на GitHub, загрузи в него всё из этой папки, ВКЛЮЧАЯ .github
   (если веб-загрузка пропустит .github: Add file -> Create new file ->
   .github/workflows/build.yml и вставь содержимое).
2. Вкладка Actions -> build -> Run workflow.
3. Скачай артефакт mods.
Локально: положи baritone-api-fabric-1.19.0.jar в libs/ и запусти `gradle build` (JDK 25, Gradle 9.9.4).

В папку mods: autowarden-1.0.0.jar, baritone-api-fabric-1.19.0.jar, Fabric API для 26.2.
Старый Baritone 1.13.1 (для 1.21.4) убрать.

ПРОВЕРИТЬ ПОД СВОЙ СЕРВЕР (config/autowarden.json)
anarchyCommand, homeCommand, combatRegex, ignoreRegex, pvpSeconds, storageHome.
Формат таймера голограммы: "1:23", "45 сек", "1 мин 5 сек" (ChestTimers.java).

СВОЙ ФОРК BARITONE
Нужен порт на 26.2 с тем же пакетом baritone.api. Всё обращение идёт через BaritoneAdapter.java:
BaritoneAPI, IBaritoneProvider.getPrimaryBaritone, ICustomGoalProcess, IPathingBehavior,
GoalNear, GoalRunAway, настройки allowBreak/Place/Parkour/Vines/Sprint.
