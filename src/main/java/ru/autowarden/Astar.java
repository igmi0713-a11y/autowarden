package ru.autowarden;

import java.util.*;

/** A* по блокам. Без классов Minecraft, поэтому проверяется отдельными тестами. */
final class Astar {
    record Pos(int x, int y, int z) {
        Pos add(int dx, int dy, int dz) { return new Pos(x + dx, y + dy, z + dz); }
    }

    interface Terrain {
        /** Высота поверхности, на которой стоят ноги в этой клетке, или NaN, если стоять нельзя. */
        double stand(Pos p);
        /** Тело проходит через клетку. */
        boolean clear(Pos p);
        boolean climbable(Pos p);
        /** Множитель цены: меньше 1 для знакомых клеток. */
        default double weight(Pos p) { return 1; }
    }

    interface Goal {
        boolean reached(Pos p);
        double estimate(Pos p);
    }

    record Result(List<Pos> path, boolean complete) { }

    private record Node(Pos pos, Node parent, double cost, double total) { }

    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] DIAGONALS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    static final int MAX_FALL = 3;

    static Result find(Terrain t, Pos start, Goal goal, int limit) {
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(Node::total));
        Map<Pos, Double> best = new HashMap<>();
        Node first = new Node(start, null, 0, goal.estimate(start));
        Node closest = first;
        open.add(first);
        best.put(start, 0.0);
        for (int seen = 0; !open.isEmpty() && seen < limit; seen++) {
            Node n = open.poll();
            if (n.cost > best.get(n.pos)) continue;
            if (goal.reached(n.pos)) return new Result(unwind(n), true);
            if (goal.estimate(n.pos) < goal.estimate(closest.pos)) closest = n;
            for (Map.Entry<Pos, Double> e : neighbours(t, n.pos).entrySet()) {
                double cost = n.cost + e.getValue() * t.weight(e.getKey());
                if (cost >= best.getOrDefault(e.getKey(), Double.MAX_VALUE)) continue;
                best.put(e.getKey(), cost);
                open.add(new Node(e.getKey(), n, cost, cost + goal.estimate(e.getKey())));
            }
        }
        return new Result(unwind(closest), false);
    }

    /** Можно ли пройти из a в b по прямой на одной высоте (с учётом ширины игрока). */
    static boolean straight(Terrain t, Pos a, Pos b) {
        if (a.y() != b.y()) return false;
        double dx = b.x() - a.x(), dz = b.z() - a.z(), len = Math.hypot(dx, dz);
        if (len == 0) return true;
        double sx = -dz / len * 0.35, sz = dx / len * 0.35;
        for (double d = 0; d <= len; d += 0.2) {
            for (int side = -1; side <= 1; side++) {
                Pos c = new Pos((int) Math.floor(a.x() + 0.5 + dx * d / len + sx * side), a.y(),
                        (int) Math.floor(a.z() + 0.5 + dz * d / len + sz * side));
                if (Double.isNaN(t.stand(c))) return false;
            }
        }
        return true;
    }

    private static List<Pos> unwind(Node n) {
        LinkedList<Pos> path = new LinkedList<>();
        for (; n != null; n = n.parent) path.addFirst(n.pos);
        return path;
    }

    static Map<Pos, Double> neighbours(Terrain t, Pos p) {
        Map<Pos, Double> out = new LinkedHashMap<>();
        double here = t.stand(p);
        if (Double.isNaN(here)) here = p.y();
        for (int[] d : SIDES) {
            Pos same = p.add(d[0], 0, d[1]);
            double s = t.stand(same);
            if (!Double.isNaN(s) && s - here <= 1.2) out.put(same, 1.0);

            Pos up = same.add(0, 1, 0);
            double u = t.stand(up);
            if (!Double.isNaN(u) && u - here <= 1.2 && t.clear(p.add(0, 2, 0))) out.put(up, 2.0);

            // спуск: соседняя колонка свободна на уровне тела, ищем куда приземлиться
            if (!t.clear(same) || !t.clear(same.add(0, 1, 0))) continue;
            for (int fall = 1; fall <= MAX_FALL; fall++) {
                Pos down = same.add(0, -fall, 0);
                if (!Double.isNaN(t.stand(down))) { out.put(down, 1.0 + fall * 0.5); break; }
                if (!t.clear(down)) break;
            }
        }
        for (int[] d : DIAGONALS) {
            Pos to = p.add(d[0], 0, d[1]);
            double s = t.stand(to);
            if (Double.isNaN(s) || Math.abs(s - here) > 0.1) continue;
            if (open(t, p.add(d[0], 0, 0)) && open(t, p.add(0, 0, d[1]))) out.put(to, 1.414);
        }
        // по лозе и лестнице вниз и вверх
        Pos below = p.add(0, -1, 0);
        if (t.climbable(below) && !Double.isNaN(t.stand(below))) out.put(below, 1.5);
        Pos above = p.add(0, 1, 0);
        if (t.climbable(p) && !Double.isNaN(t.stand(above))) out.put(above, 2.5);
        return out;
    }

    /** Угол свободен и под ним есть опора, иначе по диагонали можно сорваться. */
    private static boolean open(Terrain t, Pos p) {
        return !Double.isNaN(t.stand(p)) && t.clear(p) && t.clear(p.add(0, 1, 0));
    }
}
