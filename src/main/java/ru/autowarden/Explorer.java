package ru.autowarden;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Обход всей территории: идём туда, где не были дольше всего. Квадраты 16x16. */
final class Explorer {
    static final int RADIUS = 7;                       // 7 квадратов = около 112 блоков от /home

    private final Map<Long, Long> visited = new HashMap<>();
    private Astar.Pos goal;
    private long clock;

    private static long key(int x, int z) { return ((long) (x >> 4) << 32) ^ ((z >> 4) & 0xffffffffL); }

    void mark(int x, int z) { visited.put(key(x, z), ++clock); }

    Astar.Pos goal(int baseX, int baseZ, int x, int y, int z, List<Astar.Pos> routes) {
        if (goal != null && Math.hypot(goal.x() - x, goal.z() - z) >= 8) return goal;
        if (goal != null) mark(goal.x(), goal.z());
        goal = null;
        long bestAge = Long.MAX_VALUE;
        double bestDistance = Double.MAX_VALUE;
        java.util.List<Astar.Pos> candidates = new java.util.ArrayList<>(routes);
        for (int i = -RADIUS; i <= RADIUS; i++) {
            for (int j = -RADIUS; j <= RADIUS; j++) candidates.add(new Astar.Pos(baseX + i * 16, y, baseZ + j * 16));
        }
        for (Astar.Pos c : candidates) {
            long age = visited.getOrDefault(key(c.x(), c.z()), 0L);      // 0 = ещё не были
            double distance = Math.hypot(c.x() - x, c.z() - z);
            if (distance < 8) continue;
            if (age < bestAge || (age == bestAge && distance < bestDistance)) {
                goal = c;
                bestAge = age;
                bestDistance = distance;
            }
        }
        return goal;
    }

    /** Туда не пройти: считаем квадрат посещённым. */
    void giveUp() {
        if (goal != null) mark(goal.x(), goal.z());
        goal = null;
    }

    void reset() {
        visited.clear();
        goal = null;
    }
}
