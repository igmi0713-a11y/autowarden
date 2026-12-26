package ru.autowarden;

/**
 * Оставить в инвентаре ровно 1 зелье. Один вызов = один клик по открытому сундуку.
 * slots: >0 количество инвиза, 0 пусто, -1 другой предмет. Первые chest слотов принадлежат сундуку.
 */
final class Splitter {
    enum Kind { LEFT, RIGHT, SHIFT, DONE, STUCK }
    record Click(Kind kind, int slot) { }

    static Click next(int[] slots, int chest, int carried) {
        int total = 0, stacks = 0, first = -1, last = -1;
        for (int i = chest; i < slots.length; i++) {
            if (slots[i] <= 0) continue;
            total += slots[i];
            stacks++;
            if (first < 0) first = i;
            last = i;
        }
        if (carried > 0) {
            if (total == 0) return click(Kind.RIGHT, find(slots, chest, slots.length, 0)); // кладём 1 себе
            int back = find(slots, 0, chest, 0);                                          // остаток в сундук
            if (back < 0) for (int i = 0; i < chest; i++) if (slots[i] > 0) { back = i; break; }
            return click(Kind.LEFT, back);
        }
        if (total == 1) return new Click(Kind.DONE, -1);
        if (total == 0) {
            for (int i = 0; i < chest; i++) if (slots[i] > 0) return new Click(Kind.LEFT, i);
            return new Click(Kind.STUCK, -1);
        }
        return stacks > 1 ? new Click(Kind.SHIFT, last) : new Click(Kind.LEFT, first);
    }

    private static int find(int[] slots, int from, int to, int value) {
        for (int i = from; i < to; i++) if (slots[i] == value) return i;
        return -1;
    }

    private static Click click(Kind kind, int slot) {
        return slot < 0 ? new Click(Kind.STUCK, -1) : new Click(kind, slot);
    }
}
