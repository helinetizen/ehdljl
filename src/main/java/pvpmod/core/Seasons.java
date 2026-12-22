package pvpmod.core;

import java.util.*;
import pvpmod.core.Data.*;

public final class Seasons {
    public static final long DAY = 86_400_000L;

    public record Options(boolean hearts, boolean teams, boolean primes, boolean kills, boolean survival,
                          boolean scores, boolean multipliers) {}

    public static Season start(int id, long now, int days) {
        Season s = new Season();
        s.id = id;
        s.start = now;
        s.end = now + days * DAY;
        return s;
    }

    public static void extend(Data d, int days, long now) {
        d.season.end += days * DAY;
        if (d.season.end > now) d.season.state = "ACTIVE";
    }

    public static Archive archive(Data d, long now) {
        Archive a = new Archive();
        a.id = d.season.id;
        a.start = d.season.start;
        a.end = now;
        a.rounds.addAll(d.history);
        d.players.forEach((id, p) -> a.names.put(id, p.name));
        for (Team t : d.teams.values()) a.teams.add(new TeamRecord(t.name, t.color, t.wins, List.copyOf(t.members)));
        for (KillRecord k : d.kills) a.playerPoints.merge(k.killer(), k.points(), Double::sum);
        // Vainqueurs : les équipes ayant gagné le plus de manches.
        Map<String, List<RoundRecord>> byTeam = new LinkedHashMap<>();
        for (RoundRecord r : d.history) byTeam.computeIfAbsent(r.teamId(), k -> new ArrayList<>()).add(r);
        int best = byTeam.values().stream().mapToInt(List::size).max().orElse(0);
        Set<String> players = new LinkedHashSet<>();
        for (var e : byTeam.values()) {
            if (e.size() != best) continue;
            a.winners.add(e.get(e.size() - 1).teamName());
            for (RoundRecord r : e) if (r.members() != null) players.addAll(r.members());
        }
        a.winnerPlayers.addAll(players);
        return a;
    }

    public static Archive reset(Data d, Options o, int initialHearts, int days, long now) {
        Archive a = archive(d, now);
        d.archives.add(a);
        for (PlayerData p : d.players.values()) {
            if (o.hearts()) p.hearts = initialHearts;
            if (o.kills()) p.victims.clear();
            if (o.survival()) p.survivalMs = 0;
            if (o.primes()) p.adjust = 0;
            p.fragments = 0;
        }
        if (o.teams()) d.teams.clear();
        for (Team t : d.teams.values()) {
            t.wins = 0;
            if (o.scores()) t.score = 0;
            if (o.multipliers()) { t.multiplier = 1; t.multiplierRounds = 0; }
        }
        d.round = 1;
        d.history.clear();
        d.kills.clear();
        d.cooldowns.clear();
        d.pendingFragments.clear();
        d.craft = null;
        d.season = start(a.id + 1, now, days);
        return a;
    }

    /** Classement historique des joueurs : manches gagnées, puis saisons gagnées. */
    public static List<String> leaderboard(Data d) {
        Map<String, int[]> score = new HashMap<>();
        Map<String, String> names = new HashMap<>();
        for (Archive a : d.archives) {
            names.putAll(a.names);
            for (RoundRecord r : a.rounds)
                if (r.members() != null) for (String m : r.members()) score.computeIfAbsent(m, k -> new int[2])[0]++;
            for (String m : a.winnerPlayers) score.computeIfAbsent(m, k -> new int[2])[1]++;
        }
        return score.entrySet().stream()
                .sorted((x, y) -> x.getValue()[0] != y.getValue()[0]
                        ? y.getValue()[0] - x.getValue()[0] : y.getValue()[1] - x.getValue()[1])
                .map(e -> names.getOrDefault(e.getKey(), "?") + " : " + e.getValue()[0] + " manche(s), "
                        + e.getValue()[1] + " saison(s)").toList();
    }
}
