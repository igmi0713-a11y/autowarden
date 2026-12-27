package ru.autowarden;

/** Точка мира -> точка экрана. Без классов Minecraft, проверяется тестом. */
final class Projection {
    /** dx,dy,dz: точка относительно камеры. null, если точка за спиной. */
    static float[] toScreen(double dx, double dy, double dz, float yaw, float pitch, double fov, int w, int h) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        double fx = -Math.sin(y) * Math.cos(p), fy = -Math.sin(p), fz = Math.cos(y) * Math.cos(p);
        double rx = -Math.cos(y), rz = -Math.sin(y);
        double ux = -rz * fy, uy = rz * fx - rx * fz, uz = rx * fy;
        double depth = dx * fx + dy * fy + dz * fz;
        if (depth < 0.1) return null;
        double focal = h / 2.0 / Math.tan(Math.toRadians(fov) / 2);
        return new float[]{(float) (w / 2.0 + (dx * rx + dz * rz) / depth * focal),
                (float) (h / 2.0 - (dx * ux + dy * uy + dz * uz) / depth * focal)};
    }
}
