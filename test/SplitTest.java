package ru.autowarden;

public class SplitTest {
    static void run(String name, int[] s, int chest) {
        int carried = 0, clicks = 0, before = sum(s);
        Splitter.Click c;
        while (true) {
            c = Splitter.next(s, chest, carried);
            if (c.kind() == Splitter.Kind.DONE || c.kind() == Splitter.Kind.STUCK || ++clicks > 40) break;
            int i = c.slot();
            switch (c.kind()) {                        // как кликает игра
                case LEFT -> {
                    if (carried == 0) { carried = s[i]; s[i] = 0; } else { s[i] += carried; carried = 0; }
                }
                case RIGHT -> { s[i]++; carried--; }
                default -> { s[0] += s[i]; s[i] = 0; }
            }
        }
        int mine = 0;
        for (int i = chest; i < s.length; i++) mine += Math.max(0, s[i]);
        boolean ok = c.kind() == Splitter.Kind.DONE && mine == 1 && carried == 0 && sum(s) == before;
        System.out.println((ok ? "OK   " : "FAIL ") + name + " кликов=" + clicks);
    }

    static int sum(int[] s) {
        int n = 0;
        for (int v : s) n += Math.max(0, v);
        return n;
    }

    public static void main(String[] args) {
        run("стак 16 в сундуке", new int[]{16, 0, 0, -1, 0, 0}, 3);
        run("одно зелье (без стаков)", new int[]{1, 1, 0, 0, 0, 0}, 3);
        run("у себя уже стак 5", new int[]{0, 0, 0, 5, 0, 0}, 3);
        run("у себя два стака", new int[]{0, 0, 0, 3, 4, 0}, 3);
    }
}
