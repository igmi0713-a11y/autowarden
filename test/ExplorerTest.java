package ru.autowarden;

import java.util.*;

public class ExplorerTest {
    public static void main(String[] args) {
        Explorer e = new Explorer();
        Set<String> cells = new HashSet<>();
        int x = 0, z = 0;
        for (int i = 0; i < 224; i++) {
            Astar.Pos g = e.goal(0, 0, x, 0, z, List.of());
            x = g.x();
            z = g.z();
            cells.add(x + " " + z);
        }
        System.out.println((cells.size() >= 220 ? "OK   " : "FAIL ") + "обход: разных квадратов " + cells.size() + " из 225");
    }
}
