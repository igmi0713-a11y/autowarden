AutoWarden 3.0.0, Minecraft 26.2, Fabric, Java 25. Baritone не нужен.

СБОРКА: залить всё (включая .github) в репозиторий GitHub -> Actions -> build -> Run workflow -> артефакт mods.
Или локально: JDK 25 + Gradle 9.9.4, команда `gradle build`, результат в build/libs.
В mods: autowarden-3.0.0.jar и Fabric API 26.2. Удалить старый autowarden и baritone.

В ИГРЕ: F3+P (не ставить паузу при сворачивании); клавиши бега и использования в режиме
"удерживать", не "переключать". Right Shift во время работы ставит бота на паузу, там же "Стоп".

КАК ИДЁТ БОТ: каждый тик зажимает обычные клавиши (вперёд, прыжок) и поворачивает камеру;
пакеты движения отправляет сама игра.

ЕСЛИ НЕ КОМПИЛИРУЕТСЯ: названия не проверены для SignBlockEntity.getFrontText/getBackText,
SignText.getMessages, Display.TextDisplay.textRenderState, Level.hasChunkAt,
LocalPlayer.isInWater/isUsingItem, HudElementRegistry, AbstractContainerMenu.getCarried, Mth, Inventory.getFreeSlot, KeyMappingHelper, GuiGraphicsExtractor.

НАСТРОЙКИ: config/autowarden-v2.json.
ТЕСТЫ: javac -d out src/main/java/ru/autowarden/{Astar,TimerText,Splitter}.java test/*.java && java -cp out ru.autowarden.Test && java -cp out ru.autowarden.SplitTest
