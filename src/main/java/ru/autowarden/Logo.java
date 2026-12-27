package ru.autowarden;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Эмблема: молния и буквы KILLUA, нарисованные прямоугольниками. */
final class Logo {
    private static final String[][] LETTERS = {
            {"#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"},
            {"###", ".#.", ".#.", ".#.", ".#.", ".#.", "###"},
            {"#....", "#....", "#....", "#....", "#....", "#....", "#####"},
            {"#....", "#....", "#....", "#....", "#....", "#....", "#####"},
            {"#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."},
            {".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"}};
    private static final int[][] BOLT = {{7, 6}, {6, 6}, {5, 6}, {4, 6}, {3, 6}, {2, 10}, {4, 8}, {5, 5},
            {4, 4}, {3, 4}, {2, 3}, {1, 3}, {1, 2}};

    static void draw(GuiGraphicsExtractor g, int centerX, int top) {
        int s = 4, width = 0;
        for (String[] letter : LETTERS) width += letter[0].length() * s + s;
        int x = centerX - (width + 30) / 2;
        for (int row = 0; row < BOLT.length; row++) {                 // молния
            int bx = x + BOLT[row][0] * 2, by = top - 1 + row * 2;
            g.fill(bx, by, bx + BOLT[row][1] * 2, by + 2, 0xFF7FDBFF);
            g.fill(bx + 2, by, bx + 5, by + 2, 0xFFFFFFFF);
        }
        x += 30;
        for (String[] letter : LETTERS) {
            for (int row = 0; row < letter.length; row++) {
                int color = 0xFF000000 | ((235 - row * 28) << 16) | ((245 - row * 14) << 8) | 255;
                for (int col = 0; col < letter[row].length(); col++) {
                    if (letter[row].charAt(col) != '#') continue;
                    int px = x + col * s, py = top + row * s;
                    g.fill(px + 2, py + 2, px + s + 2, py + s + 2, 0xFF14306B);   // тень
                    g.fill(px, py, px + s, py + s, color);
                }
            }
            x += letter[0].length() * s + s;
        }
        g.fill(centerX - 90, top + 34, centerX + 90, top + 35, 0xFF3A7BD5);
    }
}
