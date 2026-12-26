package ru.autowarden;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

public class ConfigScreen extends Screen {
    private static final String[] LABELS = {"Анархия склада", "Анархия лутания", "Лимит сундуков",
            "/home вардена", "Табличка инвиза", "Табличка лута"};
    private final Config config;
    private final Bot bot;

    public ConfigScreen(Config config, Bot bot) {
        super(Component.literal("AutoWarden"));
        this.config = config;
        this.bot = bot;
    }

    @Override
    protected void init() {
        field(0, config.storageAnarchy, v -> config.storageAnarchy = v);
        field(1, config.lootAnarchy, v -> config.lootAnarchy = v);
        addRenderableWidget(new LimitSlider(width / 2 - 20, rowY(2)));
        field(3, config.wardenHome, v -> config.wardenHome = v);
        field(4, config.invisSign, v -> config.invisSign = v);
        field(5, config.lootSign, v -> config.lootSign = v);
        addRenderableWidget(Button.builder(Component.literal(bot.running() ? "Стоп" : "Старт"), b -> {
            config.save();
            onClose();
            if (bot.running()) bot.stop("остановлен");
            else bot.start(minecraft);
        }).bounds(width / 2 - 105, rowY(6) + 6, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Сохранить"), b -> onClose())
                .bounds(width / 2 + 5, rowY(6) + 6, 100, 20).build());
        addRenderableWidget(Button.builder(
                Component.literal(bot.learning() ? "Обучение: выключить" : "Обучение: включить"), b -> {
            onClose();
            bot.toggleLearning(minecraft);
        }).bounds(width / 2 - 105, rowY(7) + 8, 130, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Забыть"), b -> bot.forgetRoutes())
                .bounds(width / 2 + 35, rowY(7) + 8, 70, 20).build());
    }

    private int rowY(int row) {
        return 30 + row * 24;
    }

    private void field(int row, String value, Consumer<String> setter) {
        EditBox box = new EditBox(font, width / 2 - 20, rowY(row), 140, 20, Component.literal(LABELS[row]));
        box.setMaxLength(64);
        box.setValue(value);
        box.setResponder(v -> setter.accept(v.trim()));
        addRenderableWidget(box);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        g.text(font, "AutoWarden", width / 2 - 28, 12, 0xFFFFFFFF);
        for (int i = 0; i < LABELS.length; i++) g.text(font, LABELS[i], width / 2 - 125, rowY(i) + 6, 0xFFDDDDDD);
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

    private class LimitSlider extends AbstractSliderButton {
        LimitSlider(int x, int y) {
            super(x, y, 140, 20, Component.empty(), (Math.clamp(config.chestLimit, 1, 5) - 1) / 4.0);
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
}
