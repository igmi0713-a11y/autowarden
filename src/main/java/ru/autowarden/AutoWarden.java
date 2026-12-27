package ru.autowarden;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class AutoWarden implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Config config = Config.load();
        Bot bot = new Bot(config);
        Esp.config = config;
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("killua", "esp"), Esp::render);
        KeyMapping menu = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.killua.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT,
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath("killua", "main"))));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menu.consumeClick()) {
                if (mc.gui.screen() == null) mc.gui.setScreen(new ConfigScreen(config, bot));
            }
            bot.tick(mc);
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("autowarden", "camera"),
                (graphics, delta) -> bot.camera().frame());
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> bot.onChat(message.getString()));
    }
}
