package ru.autowarden;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/** Плавный поворот: обновляется каждый кадр, а не 20 раз в секунду. */
final class Camera {
    private float yaw, pitch;
    private boolean active;
    private long last, lastFrame;

    void look(float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = pitch;
        active = true;
    }

    void release() { active = false; }

    /** Сколько градусов по горизонтали осталось довернуть. */
    float error() {
        LocalPlayer p = Minecraft.getInstance().player;
        return active ? Math.abs(Mth.wrapDegrees(yaw - p.getYRot())) : 0;
    }

    void frame() {
        lastFrame = System.nanoTime();
        step();
    }

    /** Запасной вариант, когда HUD скрыт (F1) и кадры не приходят. */
    void tick() {
        if (System.nanoTime() - lastFrame > 100_000_000L) step();
    }

    private void step() {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        LocalPlayer p = Minecraft.getInstance().player;
        if (!active || p == null) return;
        float k = 1 - (float) Math.exp(-14 * dt);       // сглаживание
        float max = 420 * dt;                            // не быстрее 420 градусов в секунду
        p.setYRot(p.getYRot() + Mth.clamp(Mth.wrapDegrees(yaw - p.getYRot()) * k, -max, max));
        p.setXRot(p.getXRot() + Mth.clamp((pitch - p.getXRot()) * k, -max, max));
    }
}
