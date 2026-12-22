package pvpmod.core;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

public final class Mechanics {
    /** ceil((cœurs - initial) / groupe), jamais négatif. */
    public static int fragmentsOnDeath(int hearts, int initial, int group) {
        return hearts <= initial ? 0 : (hearts - initial + group - 1) / group;
    }

    /** Lit "FRIDAY 20:00" ; lève une exception si le format est faux. */
    public static String normalizeSlot(String day, String time) {
        try {
            return DayOfWeek.valueOf(day.toUpperCase(Locale.ROOT)) + " " + LocalTime.parse(time);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Format attendu : FRIDAY 20:00");
        }
    }

    /** Prochaine date (ms) strictement après "after" pour l'horaire donné. */
    public static long next(String slot, ZoneId zone, long after) {
        String[] p = slot.trim().split("\\s+");
        DayOfWeek day = DayOfWeek.valueOf(p[0].toUpperCase(Locale.ROOT));
        LocalTime time = LocalTime.parse(p[1]);
        LocalDate date = Instant.ofEpochMilli(after).atZone(zone).toLocalDate().with(TemporalAdjusters.nextOrSame(day));
        long at = date.atTime(time).atZone(zone).toInstant().toEpochMilli();
        return at > after ? at : date.plusWeeks(1).atTime(time).atZone(zone).toInstant().toEpochMilli();
    }
}
