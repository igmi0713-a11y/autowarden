package ru.autowarden;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Маршруты, которые прошёл игрок в режиме обучения (по порядку). */
final class Routes {
    private final Path file;
    private final Set<Astar.Pos> points = new LinkedHashSet<>();

    Routes(Path file) {
        this.file = file;
        try {
            if (Files.exists(file)) for (String line : Files.readAllLines(file)) {
                String[] p = line.trim().split(" ");
                if (p.length == 3) points.add(new Astar.Pos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])));
            }
        } catch (IOException | NumberFormatException e) {
            System.err.println("[AutoWarden] маршруты не прочитаны: " + e);
        }
    }

    void add(Astar.Pos p) { if (points.size() < 50000) points.add(p); }
    boolean has(Astar.Pos p) { return points.contains(p); }
    int size() { return points.size(); }
    void clear() { points.clear(); save(); }

    /** Опорные точки для обхода: каждая 15-я клетка маршрута рядом с центром. */
    List<Astar.Pos> waypoints(int x, int z, int radius) {
        List<Astar.Pos> out = new ArrayList<>();
        int i = 0;
        for (Astar.Pos p : points) {
            if (Math.hypot(p.x() - x, p.z() - z) <= radius && i++ % 15 == 0) out.add(p);
        }
        return out;
    }

    void save() {
        List<String> lines = new ArrayList<>();
        for (Astar.Pos p : points) lines.add(p.x() + " " + p.y() + " " + p.z());
        try {
            Files.write(file, lines);
        } catch (IOException e) {
            System.err.println("[AutoWarden] маршруты не сохранены: " + e);
        }
    }
}
