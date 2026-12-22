package pvpmod.core;

import java.util.ArrayList;
import java.util.List;

/** Un champ = un fichier config/pvpmod/<nom>.json. Les valeurs ici sont les valeurs par défaut. */
public final class Config {
    public General general = new General();
    public Hearts hearts = new Hearts();
    public Fragments fragments = new Fragments();
    public Combat combat = new Combat();
    public Spawn spawn = new Spawn();
    public Teams teams = new Teams();
    public Primes primes = new Primes();
    public Rounds rounds = new Rounds();
    public Forge forge = new Forge();
    public Arena arena = new Arena();
    public Season season = new Season();
    public Display display = new Display();

    public static final class General {
        public String timezone = "Europe/Paris";
        public int adminPermissionLevel = 2;
    }
    public static final class Hearts {
        public int initial = 10;
        public int minimum = 10;
        public int maximum = 15;
        public double healthPerHeart = 2.0;
        public int pvpDeathReset = 10;
    }
    public static final class Fragments {
        public boolean fireResistant = true;
        public boolean neverDespawn = true;
        public boolean blockEnderChestStorage = true;
        public boolean blockShulkerStorage = true;
        public int fragmentsPerGroup = 3;
        public int roundWinRewardPerMember = 1;
    }
    public static final class Combat {
        public int combatTagSeconds = 30;
        public boolean disconnectDuringCombatCountsAsPvp = true;
        public boolean environmentalDeathDuringCombatCountsAsPvp = true;
        public boolean postDeathProtection = false;
        public List<String> blockedCommands = list("tp","teleport","spawn","home","back","warp","rtp","tpa","tpaccept","spreadplayers");
        public boolean blockEnderPearlAndChorus = false;
        public boolean adminsBypassCombatRestrictions = true;
    }
    public static final class Spawn {
        public boolean enabled = true;
        public boolean protectionEnabled = true;
        public boolean configured = false;
        public String dimension = "minecraft:overworld";
        public int minX = 0;
        public int minY = 0;
        public int minZ = 0;
        public int maxX = 0;
        public int maxY = 0;
        public int maxZ = 0;
        public boolean disablePvp = true;
        public boolean disableBlockBreak = true;
        public boolean disableBlockPlace = true;
        public boolean disableProtectedInteractions = true;
        public boolean creativeAdminBypass = true;
    }
    public static final class Teams {
        public boolean includeOfflineMembers = true;
        public boolean friendlyFire = false;
    }
    public static final class Primes {
        public double heartWeight = 1;
        public double killWeight = 3;
        public double survivalIntervalHours = 24;
        public double survivalPointsPerInterval = 1;
        public double survivalBonusMax = 3;
        public boolean countOnlineSurvivalOnly = true;
        public boolean resetKillsOnDeath = true;
        public boolean resetSurvivalOnDeath = true;
        public int repeatVictimCooldownSeconds = 3600;
        public double minimumPoints = 1;
        public boolean soloPlayersAreTargets = true;
    }
    public static final class Rounds {
        public double targetPoints = 300;
        public List<String> rewardCommands = list();
        public boolean winnerPenaltyEnabled = true;
        public double winnerMultiplier = 1.30;
        public int winnerPenaltyRounds = 1;
        public boolean allowStacking = false;
    }
    public static final class Forge {
        public boolean enabled = true;
        public boolean configured = false;
        public String dimension = "minecraft:overworld";
        public int x = 0;
        public int y = 0;
        public int z = 0;
        public int durationSeconds = 180;
        public int minimumOnlinePlayersAtStart = 3;
        public int maximumPlayerDistance = 15;
        public int fragmentsRequired = 1;
        public int diamondBlocksRequired = 4;
        public int netheriteIngotsRequired = 1;
    }
    public static final class Arena {
        public boolean enabled = true;
        public boolean configured = false;
        public String dimension = "minecraft:overworld";
        public int centerX = 0;
        public int centerY = 0;
        public int centerZ = 0;
        public int radius = 45;
        public int durationMinutes = 30;
        public int minimumEventsPerWeek = 1;
        public int maximumEventsPerWeek = 2;
        public int announceHoursBefore = 24;
        public boolean closeAfterServerRestart = true;
        public List<String> schedule = list("FRIDAY 20:00","SATURDAY 20:00");
        public List<String> allowedOres = list();
    }
    public static final class Season {
        public boolean enabled = true;
        public int durationDays = 42;
        public boolean allowExtension = true;
        public boolean resetWorld = true;
        public boolean resetPlayerHearts = true;
        public boolean resetTeams = true;
        public boolean resetSeasonalPrimes = true;
        public boolean resetKillSeries = true;
        public boolean resetSurvivalStatistics = true;
        public boolean resetTemporaryScores = true;
        public boolean resetTemporaryMultipliers = true;
        public boolean createBackupBeforeReset = true;
        public List<String> resetCommands = list();
        public List<String> winnerCommands = list();
    }
    public static final class Display {
        public boolean enabled = true;
        public boolean showOfflinePlayers = true;
        public boolean sortByPrime = true;
        public double scale = 1.0;
    }

    private static List<String> list(String... values) { return new ArrayList<>(List.of(values)); }
}
