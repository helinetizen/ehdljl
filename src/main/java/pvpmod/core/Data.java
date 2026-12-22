package pvpmod.core;

import java.util.*;

/** Tout ce qui est sauvegardé (pvpmod/data.json). UUID sous forme de texte. */
public final class Data {
    public static final int FORMAT = 3;
    public int version = FORMAT;
    /** "fabric" une fois les données reprises ; absent dans les sauvegardes NeoForge. */
    public String platform;

    // Primes et manches
    public int round = 1;
    public Map<String, PlayerData> players = new LinkedHashMap<>();
    public Map<String, Team> teams = new LinkedHashMap<>();
    public Map<String, Long> cooldowns = new HashMap<>();
    public List<RoundRecord> history = new ArrayList<>();
    public List<KillRecord> kills = new ArrayList<>();
    public String boardDimension;
    public double boardX, boardY, boardZ;

    // Récompenses en attente
    public Map<String, Integer> pendingFragments = new HashMap<>();
    public Map<String, List<String>> pendingCommands = new HashMap<>();
    public List<Drop> drops = new ArrayList<>();

    // Zones et activités
    public Point pos1, pos2, spawnPoint;
    public String forgeBlock;
    public Craft craft;
    public Arena arena = new Arena();

    // Saisons
    public Season season;
    public List<Archive> archives = new ArrayList<>();

    public static final class PlayerData {
        public String name = "?";
        public int hearts = 10;
        public Set<String> victims = new LinkedHashSet<>();
        public long survivalMs;
        public double adjust;
        /** Dernier nombre de fragments vu dans son inventaire. */
        public int fragments;
    }

    public static final class Team {
        public String id, name, color;
        public List<String> members = new ArrayList<>();
        public double score;
        public int wins;
        public double multiplier = 1;
        public int multiplierRounds;
    }

    public static final class Craft {
        public String player, name;
        public long remainingMs;
        /** Objets consommés, au format SNBT. */
        public List<String> ingredients = new ArrayList<>();
    }

    public static final class Arena {
        public boolean open;
        public long remainingMs, lastOpened;
        public Map<String, Long> announced = new HashMap<>();
        public String dimension;
        /** "x y z" -> état d'origine du bloc (SNBT). */
        public Map<String, String> blocks = new LinkedHashMap<>();
        /** Horaire ajouté en jeu -> pas d'ouverture avant cette date (préavis). */
        public Map<String, Long> notBefore = new HashMap<>();
    }

    public static final class Season {
        public int id = 1;
        public long start, end;
        public String state = "ACTIVE"; // ACTIVE, PREPARED, FINISHED
    }

    public static final class Archive {
        public int id;
        public long start, end;
        public List<TeamRecord> teams = new ArrayList<>();
        public List<String> winners = new ArrayList<>();
        public List<String> winnerPlayers = new ArrayList<>();
        public List<RoundRecord> rounds = new ArrayList<>();
        public Map<String, Double> playerPoints = new HashMap<>();
        public Map<String, String> names = new HashMap<>();
    }

    public record Point(String dimension, int x, int y, int z) {}
    public record Drop(Point at, String item) {}
    public record TeamRecord(String name, String color, int wins, List<String> members) {}
    public record RoundRecord(int round, String teamId, String teamName, double score, long time, List<String> members) {}
    public record KillRecord(long time, String killer, String victim, String teamId, double points) {}
}
