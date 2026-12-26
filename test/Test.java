package ru.autowarden;

import java.util.*;

public class Test {
    static Set<Astar.Pos> solid = new HashSet<>(), vine = new HashSet<>();
    static final Astar.Terrain T = new Astar.Terrain() {
        public double stand(Astar.Pos p) {
            if (!clear(p) || !clear(p.add(0, 1, 0))) return Double.NaN;
            return vine.contains(p) || solid.contains(p.add(0, -1, 0)) ? p.y() : Double.NaN;
        }
        public boolean clear(Astar.Pos p) { return !solid.contains(p); }
        public boolean climbable(Astar.Pos p) { return vine.contains(p); }
    };

    static void floor(int x1, int x2, int y) {
        for (int x = x1; x <= x2; x++) for (int z = -3; z <= 3; z++) solid.add(new Astar.Pos(x, y, z));
    }

    static void run(String name, Astar.Pos goal, boolean expected) {
        Astar.Result r = Astar.find(T, new Astar.Pos(0, 1, 0), new Astar.Goal() {
            public boolean reached(Astar.Pos p) { return p.equals(goal); }
            public double estimate(Astar.Pos p) {
                return Math.abs(p.x() - goal.x()) + Math.abs(p.y() - goal.y()) + Math.abs(p.z() - goal.z());
            }
        }, 8000);
        System.out.println((r.complete() == expected ? "OK   " : "FAIL ") + name + " шагов=" + r.path().size());
        solid.clear();
        vine.clear();
    }

    public static void main(String[] args) {
        floor(0, 10, 0);
        run("ровный пол", new Astar.Pos(10, 1, 0), true);

        floor(0, 10, 0);
        for (int z = -3; z <= 2; z++) for (int y = 1; y <= 2; y++) solid.add(new Astar.Pos(5, y, z));
        run("обход стены", new Astar.Pos(10, 1, 0), true);

        floor(0, 10, 0);
        for (int z = -3; z <= 3; z++) solid.add(new Astar.Pos(5, 1, z));
        run("прыжок на блок", new Astar.Pos(10, 1, 0), true);

        floor(0, 4, 0); floor(5, 10, -10);
        for (int y = -9; y <= 1; y++) vine.add(new Astar.Pos(5, y, 0));
        run("спуск на 10 по лозе", new Astar.Pos(10, -9, 0), true);

        floor(0, 4, 0); floor(5, 10, -10);
        run("обрыв 10 без лозы не прыгаем", new Astar.Pos(10, -9, 0), false);

        floor(0, 10, 0);
        for (int z = -3; z <= 3; z++) for (int y = 1; y <= 3; y++) solid.add(new Astar.Pos(5, y, z));
        run("глухая стена", new Astar.Pos(10, 1, 0), false);

        floor(0, 10, 0);
        System.out.println((Astar.straight(T, new Astar.Pos(0, 1, -2), new Astar.Pos(10, 1, 2)) ? "OK   " : "FAIL ") + "прямая по пустому полу");
        solid.add(new Astar.Pos(5, 1, 0));
        System.out.println((!Astar.straight(T, new Astar.Pos(0, 1, 0), new Astar.Pos(10, 1, 0)) ? "OK   " : "FAIL ") + "прямая не идёт сквозь блок");
        solid.clear();

        for (String s : new String[]{"1:23", "§c00:09", "45 сек", "1 мин 5 сек", "Сундук"})
            System.out.println(s + " -> " + TimerText.parse(s));
    }
}
