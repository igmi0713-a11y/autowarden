package ru.autowarden;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Всё рисуется поверх HUD, поэтому видно через стены. Контур игрока делается миксинами. */
public final class Esp {
    private static final EquipmentSlot[] GEAR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
    public static Config config;

    static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (config == null || mc.player == null || mc.level == null || mc.gui.screen() != null) return;
        var camera = mc.getEntityRenderDispatcher().camera;
        if (camera == null) return;
        View view = new View(camera.position(), mc.player.getViewYRot(delta.getGameTimeDeltaPartialTick(true)),
                mc.player.getViewXRot(delta.getGameTimeDeltaPartialTick(true)), mc.options.fov().get(),
                mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        float partial = delta.getGameTimeDeltaPartialTick(true);

        if (config.boxEsp || config.nameTags) {
            for (Player p : mc.level.players()) {
                if (p == mc.player || !p.isAlive()) continue;
                Vec3 pos = p.getPosition(partial);
                if (config.boxEsp) box(g, view, pos, p);
                if (config.nameTags) nameTag(g, mc, view, pos.add(0, p.getBbHeight() + 0.4, 0), p);
            }
        }
        if (config.itemEsp) {
            int shown = 0;
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof ItemEntity item) || e.distanceTo(mc.player) > 64 || shown++ > 150) continue;
                float[] s = view.project(e.getPosition(partial).add(0, 0.5, 0));
                if (s == null) continue;
                ItemStack stack = item.getItem();
                String text = stack.getHoverName().getString() + (stack.getCount() > 1 ? " x" + stack.getCount() : "");
                label(g, mc, text, (int) s[0], (int) s[1], 0xFFFFFFFF);
            }
        }
    }

    private record View(Vec3 camera, float yaw, float pitch, double fov, int w, int h) {
        float[] project(Vec3 p) {
            return Projection.toScreen(p.x - camera.x, p.y - camera.y, p.z - camera.z, yaw, pitch, fov, w, h);
        }
    }

    private static void box(GuiGraphicsExtractor g, View view, Vec3 pos, Player p) {
        double r = p.getBbWidth() / 2;
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            float[] s = view.project(pos.add((i & 1) == 0 ? -r : r, (i & 2) == 0 ? 0 : p.getBbHeight(),
                    (i & 4) == 0 ? -r : r));
            if (s == null) return;
            minX = Math.min(minX, s[0]);
            maxX = Math.max(maxX, s[0]);
            minY = Math.min(minY, s[1]);
            maxY = Math.max(maxY, s[1]);
        }
        int x1 = (int) minX, y1 = (int) minY, x2 = (int) maxX, y2 = (int) maxY, c = 0xFF000000 | config.boxColor;
        g.fill(x1, y1, x2, y1 + 1, c);
        g.fill(x1, y2 - 1, x2, y2, c);
        g.fill(x1, y1, x1 + 1, y2, c);
        g.fill(x2 - 1, y1, x2, y2, c);
    }

    private static void nameTag(GuiGraphicsExtractor g, Minecraft mc, View view, Vec3 at, Player p) {
        float[] s = view.project(at);
        if (s == null) return;
        String status = (p.isCrouching() ? " [присел]" : "") + (p.isInvisible() ? " [инвиз]" : "")
                + (p.isOnFire() ? " [горит]" : "");
        float hp = p.getHealth() + p.getAbsorptionAmount();
        int color = hp > 14 ? 0xFF55FF55 : hp > 7 ? 0xFFFFFF55 : 0xFFFF5555;
        int x = (int) s[0], y = (int) s[1];
        label(g, mc, p.getName().getString() + "  " + Math.round(hp) + " HP" + status, x, y, color);
        int count = 0;
        for (EquipmentSlot slot : GEAR) if (!p.getItemBySlot(slot).isEmpty()) count++;
        int ix = x - count * 9;
        for (EquipmentSlot slot : GEAR) {
            ItemStack stack = p.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            g.item(stack, ix, y - 22);          // только иконка, без чар
            ix += 18;
        }
    }

    private static void label(GuiGraphicsExtractor g, Minecraft mc, String text, int x, int y, int color) {
        int half = mc.font.width(text) / 2;
        g.fill(x - half - 2, y - 2, x + half + 2, y + 10, 0x90000000);
        g.text(mc.font, text, x - half, y, color);
    }
}
