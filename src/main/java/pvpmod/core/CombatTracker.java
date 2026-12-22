package pvpmod.core;

import java.util.*;

/** Marquage de combat (en mémoire). */
public final class CombatTracker {
    private static final class Tag { long until, hitAt; String attacker; }
    private final Map<String, Tag> tags = new HashMap<>();

    /** Un échange marque les deux joueurs ; seul celui qui reçoit mémorise un attaquant. */
    public void hit(String attacker, String victim, long now, long durationMs) {
        tag(attacker, now, durationMs);
        Tag v = tag(victim, now, durationMs);
        v.attacker = attacker;
        v.hitAt = now;
    }

    public Tag tag(String id, long now, long durationMs) {
        Tag t = tags.computeIfAbsent(id, k -> new Tag());
        if (t.until < now) t.attacker = null;
        t.until = now + durationMs;
        return t;
    }

    public long remaining(String id, long now) {
        Tag t = tags.get(id);
        return t == null ? 0 : Math.max(0, t.until - now);
    }

    public boolean tagged(String id, long now) { return remaining(id, now) > 0; }

    public String attacker(String id, long now, long windowMs) {
        Tag t = tags.get(id);
        return t == null || t.attacker == null || !tagged(id, now) || now - t.hitAt > windowMs ? null : t.attacker;
    }

    public void clear(String id) { tags.remove(id); }
    public void clearAll() { tags.clear(); }
}
