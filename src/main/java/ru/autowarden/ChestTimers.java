package ru.autowarden;

import net.minecraft.core.BlockPos;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Разбор таймеров голограмм и память о сундуках. */
public class ChestTimers {
    private static final Pattern CLOCK = Pattern.compile("(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{2})");
    private static final Pattern MIN = Pattern.compile("(\\d+)\\s*(?:мин|м\\b|min)", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern SEC = Pattern.compile("(\\d+)\\s*(?:сек|с\\b|sec|s\\b)", Pattern.UNICODE_CHARACTER_CLASS);

    private final Map<BlockPos, Long> opensAt = new HashMap<>();
    private final Map<BlockPos, Long> skipUntil = new HashMap<>();

    static OptionalInt parse(String text) {
        String t = text.replaceAll("§.", "").toLowerCase();
        Matcher c = CLOCK.matcher(t);
        if (c.find()) {
            int h = c.group(1) == null ? 0 : Integer.parseInt(c.group(1));
            return OptionalInt.of(h * 3600 + Integer.parseInt(c.group(2)) * 60 + Integer.parseInt(c.group(3)));
        }
        int total = 0;
        boolean found = false;
        Matcher m = MIN.matcher(t);
        if (m.find()) { total += Integer.parseInt(m.group(1)) * 60; found = true; }
        Matcher s = SEC.matcher(t);
        if (s.find()) { total += Integer.parseInt(s.group(1)); found = true; }
        return found ? OptionalInt.of(total) : OptionalInt.empty();
    }

    void remember(BlockPos pos, int seconds) {
        opensAt.put(pos.immutable(), System.currentTimeMillis() + seconds * 1000L);
    }

    /** Секунды до открытия: по голограмме, иначе по памяти, иначе 0. */
    int secondsLeft(BlockPos pos, String hologram) {
        OptionalInt seen = parse(hologram);
        if (seen.isPresent()) {
            remember(pos, seen.getAsInt());
            return seen.getAsInt();
        }
        Long at = opensAt.get(pos);
        return at == null ? 0 : (int) Math.max(0, (at - System.currentTimeMillis()) / 1000);
    }

    void skip(BlockPos pos, int seconds) {
        skipUntil.put(pos.immutable(), System.currentTimeMillis() + seconds * 1000L);
        opensAt.remove(pos);
    }

    boolean skipped(BlockPos pos) {
        return skipUntil.getOrDefault(pos, 0L) > System.currentTimeMillis();
    }

    void clear() {
        opensAt.clear();
        skipUntil.clear();
    }
}
