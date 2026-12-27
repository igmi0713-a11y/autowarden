package ru.autowarden;

public class ProjectionTest {
    static void check(String name, boolean ok) { System.out.println((ok ? "OK   " : "FAIL ") + name); }

    public static void main(String[] args) {
        float[] c = Projection.toScreen(0, 0, 10, 0, 0, 70, 800, 600);
        check("прямо по курсу в центре", Math.abs(c[0] - 400) < 0.1 && Math.abs(c[1] - 300) < 0.1);
        check("справа (юг: запад) правее", Projection.toScreen(-2, 0, 10, 0, 0, 70, 800, 600)[0] > 400);
        check("выше на экране выше", Projection.toScreen(0, 2, 10, 0, 0, 70, 800, 600)[1] < 300);
        check("за спиной не рисуем", Projection.toScreen(0, 0, -10, 0, 0, 70, 800, 600) == null);
        float[] d = Projection.toScreen(0, -10, 10, 0, 45, 70, 800, 600);
        check("взгляд вниз", Math.abs(d[1] - 300) < 0.1);
    }
}
