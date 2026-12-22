package pvpmod.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import pvpmod.core.Data.*;

/** Règles du jeu, sans aucune dépendance à Minecraft. */
public final class Rules {
    public final Data data;
    public Config c;
    public Set<String> online = new HashSet<>();

    public Rules(Data data, Config c) { this.data = data; this.c = c; }

    /** Arrondi unique du système : 1 décimale, demi supérieur. */
    public static double round(double v) {
        return BigDecimal.valueOf(v).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    public PlayerData player(String id) {
        return data.players.computeIfAbsent(id, k -> {
            PlayerData p = new PlayerData();
            p.hearts = c.hearts.initial;
            return p;
        });
    }

    public Team teamOf(String id) {
        for (Team t : data.teams.values()) if (t.members.contains(id)) return t;
        return null;
    }

    public Team teamByName(String name) {
        for (Team t : data.teams.values()) if (t.name.equalsIgnoreCase(name)) return t;
        throw new IllegalArgumentException("Équipe inconnue : " + name);
    }

    /** Une équipe participe dès qu'elle a au moins un membre. */
    public boolean active(Team t) { return t != null && !t.members.isEmpty(); }

    public double survivalBonus(String id) {
        long interval = Math.max(1, (long) (c.primes.survivalIntervalHours * 3_600_000));
        return Math.min(c.primes.survivalBonusMax, (player(id).survivalMs / interval) * c.primes.survivalPointsPerInterval);
    }

    private double basePrime(String id) {
        PlayerData p = player(id);
        return p.hearts * c.primes.heartWeight + p.victims.size() * c.primes.killWeight + survivalBonus(id);
    }

    public double prime(String id) { return Math.max(0, round(basePrime(id) + player(id).adjust)); }

    public void setPrime(String id, double value) { player(id).adjust = value - basePrime(id); }

    public double multiplier(String id) {
        Team t = teamOf(id);
        return t == null ? 1 : t.multiplier;
    }

    public double effective(String id) { return round(prime(id) * multiplier(id)); }

    /** Déplace un joueur ; les délais déjà posés restent attachés au joueur et aux équipes. */
    public void moveMember(Team target, String id) {
        if (teamOf(id) == target) throw new IllegalArgumentException("Il est déjà dans cette équipe.");
        data.teams.values().forEach(t -> t.members.remove(id));
        target.members.add(id);
    }

    public double power(Team t) {
        double sum = 0;
        for (String m : t.members) if (c.teams.includeOfflineMembers || online.contains(m)) sum += effective(m);
        return round(sum);
    }

    // ---------- Équipes (taille libre) ----------

    private void checkNameFree(String name) {
        if (data.teams.values().stream().anyMatch(t -> t.name.equalsIgnoreCase(name)))
            throw new IllegalArgumentException("Ce nom d'équipe est déjà pris.");
    }

    public Team createTeam(String name, String color, Collection<String> members) {
        checkNameFree(name);
        for (String m : members)
            if (teamOf(m) != null) throw new IllegalArgumentException(player(m).name + " a déjà une équipe.");
        Team t = new Team();
        t.id = UUID.randomUUID().toString();
        t.name = name;
        t.color = color;
        t.members.addAll(new LinkedHashSet<>(members));
        data.teams.put(t.id, t);
        return t;
    }

    public void addMember(Team t, String id) {
        if (teamOf(id) != null) throw new IllegalArgumentException(player(id).name + " a déjà une équipe.");
        t.members.add(id);
    }

    public void removeMember(Team t, String id) {
        if (!t.members.remove(id)) throw new IllegalArgumentException("Ce joueur n'est pas dans l'équipe.");
    }

    public void rename(Team t, String name) {
        checkNameFree(name);
        t.name = name;
    }

    // ---------- Temps de survie ----------

    public void addSurvival(Collection<String> alive, long deltaMs) {
        Collection<String> ids = c.primes.countOnlineSurvivalOnly ? alive : data.players.keySet();
        for (String id : ids) player(id).survivalMs += deltaMs;
    }

    // ---------- Mort et points ----------

    /** points = 0 si aucun point ; win != null si la manche vient de se terminer. */
    public record KillResult(double points, String reason, String team, RoundRecord win) {}

    public KillResult death(String killer, String victim, long now) {
        double points = 0;
        String reason = "aucun attaquant";
        if (killer != null && !killer.equals(victim)) {
            Team kt = teamOf(killer), vt = teamOf(victim);
            if (kt != null && kt == vt) {
                reason = "coéquipier";
            } else if (!c.primes.soloPlayersAreTargets && vt == null) {
                reason = "victime hors compétition";
            } else {
                double value = effective(victim); // calculée AVANT la réinitialisation
                player(killer).victims.add(victim);
                if (kt == null) {
                    reason = "tu n'as pas d'équipe";
                } else if (locked("t:" + kt.id, victim, now) || locked("p:" + killer, victim, now)) {
                    reason = "délai de récupération";
                } else {
                    points = Math.max(c.primes.minimumPoints, value);
                    kt.score = round(kt.score + points);
                    data.kills.add(new KillRecord(now, killer, victim, kt.id, points));
                    // Verrou d'équipe + verrou de chaque membre : changer d'équipe ne contourne rien.
                    data.cooldowns.put("t:" + kt.id + "|" + victim, now);
                    for (String m : kt.members) data.cooldowns.put("p:" + m + "|" + victim, now);
                    reason = "ok";
                }
            }
        }
        PlayerData v = player(victim);
        if (c.primes.resetKillsOnDeath) v.victims.clear();
        if (c.primes.resetSurvivalOnDeath) v.survivalMs = 0;
        v.adjust = 0;
        String team = points > 0 ? teamOf(killer).name : null;
        return new KillResult(points, reason, team, checkWin(now));
    }

    private boolean locked(String who, String victim, long now) {
        Long last = data.cooldowns.get(who + "|" + victim);
        return last != null && now - last < c.primes.repeatVictimCooldownSeconds * 1000;
    }

    // ---------- Manches ----------

    public RoundRecord addPoints(Team t, double value, long now) {
        t.score = Math.max(0, round(t.score + value));
        return checkWin(now);
    }

    public RoundRecord checkWin(long now) {
        return data.teams.values().stream()
                .filter(t -> active(t) && t.score >= c.rounds.targetPoints)
                .max(Comparator.comparingDouble(t -> t.score))
                .map(t -> finishRound(t, now)).orElse(null);
    }

    public RoundRecord finishRound(Team winner, long now) {
        if (!active(winner)) throw new IllegalArgumentException("Une équipe vide ne peut pas gagner.");
        RoundRecord record = new RoundRecord(data.round, winner.id, winner.name, winner.score, now,
                List.copyOf(winner.members));
        data.history.add(record);
        winner.wins++;
        double previous = winner.multiplier;
        for (Team t : data.teams.values()) {
            t.score = 0;
            if (t.multiplierRounds > 0) t.multiplierRounds--;
            if (t.multiplierRounds == 0) t.multiplier = 1;
        }
        if (c.rounds.winnerPenaltyEnabled) {
            winner.multiplier = c.rounds.allowStacking ? previous * c.rounds.winnerMultiplier : c.rounds.winnerMultiplier;
            winner.multiplierRounds = c.rounds.winnerPenaltyRounds;
        }
        data.round++;
        return record;
    }
}
