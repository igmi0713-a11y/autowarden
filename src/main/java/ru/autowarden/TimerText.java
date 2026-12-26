package ru.autowarden;

import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class TimerText {
    private static final Pattern CLOCK = Pattern.compile("(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{2})");
    private static final Pattern MIN = Pattern.compile("(\\d+)\\s*(?:мин|м\\b|min|m\\b)", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern SEC = Pattern.compile("(\\d+)\\s*(?:сек|с\\b|sec|s\\b)", Pattern.UNICODE_CHARACTER_CLASS);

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
}
