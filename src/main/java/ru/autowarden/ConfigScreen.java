package ru.autowarden;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class ConfigScreen extends Screen {
    private static final String[] TABS = {"AutoWarden", "ESP", "Конфиг"};
    private static int tab;

    private record Text(String text, int x, int y) { }

    private final Config config;
    private final Bot bot;
    private final List<Text> labels = new ArrayList<>();

    public ConfigScreen(Config config, Bot bot) {
        super(Component.literal("Killua"));
        this.config = config;
        this.bot = bot;
    }

    @Override
    protected void init() {
        labels.clear();
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            Button b = Button.builder(Component.literal(TABS[i]), x -> { tab = index; rebuildWidgets(); })
                    .bounds(width / 2 - 135 + i * 92, 46, 86, 18).build();
            b.active = i != tab;
            addRenderableWidget(b);
        }
        if (tab == 0) warden();
        else if (tab == 1) esp();
        else settings();
    }

    private void warden() {
        button(bot.running() ? "Стоп" : "Старт", 0, () -> {
            onClose();
            if (bot.running()) bot.stop("остановлен");
            else bot.start(minecraft);
        });
        toggle("Убегать от вардена", width / 2 - 90, row(1), 180,
                () -> config.fleeWarden, v -> config.fleeWarden = v);
        button(bot.learning() ? "Обучение: выключить" : "Обучение: включить", 2, () -> {
            onClose();
            bot.toggleLearning(minecraft);
        });
        button("Забыть маршруты", 3, bot::forgetRoutes);
    }

    private void esp() {
        int left = width / 2 - 150, right = width / 2 + 10;
        toggle("NameTags", left, row(0), 140, () -> config.nameTags, v -> config.nameTags = v);
        toggle("ItemESP", right, row(0), 140, () -> config.itemEsp, v -> config.itemEsp = v);
        toggle("Box", left, row(1), 140, () -> config.boxEsp, v -> config.boxEsp = v);
        toggle("Контур", right, row(1), 140, () -> config.outlineEsp, v -> config.outlineEsp = v);
        picker(left, () -> config.boxColor, v -> config.boxColor = v);
        picker(right, () -> config.outlineColor, v -> config.outlineColor = v);
    }

    private void picker(int x, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
        EditBox hex = new EditBox(font, x, row(2), 118, 18, Component.literal("HEX"));
        hex.setMaxLength(7);
        hex.setValue(String.format("#%06X", get.getAsInt()));
        Channel[] channels = new Channel[3];
        for (int i = 0; i < 3; i++) {
            channels[i] = new Channel(x, row(3 + i), "RGB".substring(i, i + 1), 16 - i * 8, get, set, hex);
        }
        hex.setResponder(v -> {
            if (!v.matches("#?[0-9a-fA-F]{6}")) return;
            set.accept(Integer.parseInt(v.replace("#", ""), 16));
            for (Channel c : channels) c.sync();
        });
        addRenderableWidget(hex);
        for (Channel c : channels) addRenderableWidget(c);
    }

    private void settings() {
        field(0, "Анархия склада", config.storageAnarchy, v -> config.storageAnarchy = v);
        field(1, "Анархия лутания", config.lootAnarchy, v -> config.lootAnarchy = v);
        labels.add(new Text("Лимит сундуков", width / 2 - 135, row(2) + 5));
        addRenderableWidget(new Limit(width / 2 - 20, row(2)));
        field(3, "/home вардена", config.wardenHome, v -> config.wardenHome = v);
        field(4, "Табличка инвиза", config.invisSign, v -> config.invisSign = v);
        field(5, "Табличка лута", config.lootSign, v -> config.lootSign = v);
    }

    private int row(int i) {
        return 72 + i * 22;
    }

    private void button(String text, int row, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> action.run())
                .bounds(width / 2 - 90, row(row), 180, 20).build());
    }

    private void toggle(String name, int x, int y, int w, BooleanSupplier get, Consumer<Boolean> set) {
        addRenderableWidget(Button.builder(Component.literal(name + ": " + (get.getAsBoolean() ? "вкл" : "выкл")), b -> {
            set.accept(!get.getAsBoolean());
            config.save();
            rebuildWidgets();
        }).bounds(x, y, w, 20).build());
    }

    private void field(int row, String name, String value, Consumer<String> setter) {
        labels.add(new Text(name, width / 2 - 135, row(row) + 5));
        EditBox box = new EditBox(font, width / 2 - 20, row(row), 150, 18, Component.literal(name));
        box.setMaxLength(64);
        box.setValue(value);
        box.setResponder(v -> setter.accept(v.trim()));
        addRenderableWidget(box);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        Logo.draw(g, width / 2, 8);
        for (Text t : labels) g.text(font, t.text(), t.x(), t.y(), 0xFFDDDDDD);
        if (tab == 1) {
            g.fill(width / 2 - 28, row(2), width / 2 - 10, row(2) + 18, 0xFF000000 | config.boxColor);
            g.fill(width / 2 + 132, row(2), width / 2 + 150, row(2) + 18, 0xFF000000 | config.outlineColor);
        }
    }

    @Override
    public void onClose() {
        config.save();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private class Limit extends AbstractSliderButton {
        Limit(int x, int y) {
            super(x, y, 150, 18, Component.empty(), (Math.clamp(config.chestLimit, 1, 5) - 1) / 4.0);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal("Сундуков: " + config.chestLimit));
        }

        @Override
        protected void applyValue() {
            config.chestLimit = 1 + (int) Math.round(value * 4);
        }
    }

    private static class Channel extends AbstractSliderButton {
        private final String name;
        private final int shift;
        private final java.util.function.IntSupplier get;
        private final java.util.function.IntConsumer set;
        private final EditBox hex;

        Channel(int x, int y, String name, int shift, java.util.function.IntSupplier get,
                java.util.function.IntConsumer set, EditBox hex) {
            super(x, y, 140, 20, Component.empty(), ((get.getAsInt() >> shift) & 255) / 255.0);
            this.name = name;
            this.shift = shift;
            this.get = get;
            this.set = set;
            this.hex = hex;
            updateMessage();
        }

        void sync() {
            value = ((get.getAsInt() >> shift) & 255) / 255.0;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(name + ": " + (int) Math.round(value * 255)));
        }

        @Override
        protected void applyValue() {
            set.accept((get.getAsInt() & ~(255 << shift)) | ((int) Math.round(value * 255) << shift));
            hex.setValue(String.format("#%06X", get.getAsInt()));
        }
    }
}
