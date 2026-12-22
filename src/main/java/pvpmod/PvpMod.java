package pvpmod;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.time.ZoneId;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pvpmod.core.*;
import pvpmod.mixin.ServerPlayerAccessor;

public final class PvpMod implements ModInitializer {
    static final Logger LOG = LoggerFactory.getLogger("pvpmod");
    static Config config;
    static MinecraftServer server;
    static Rules rules;
    static boolean stopping;
    static String version;
    private static Path dataFile, configDir;
    private final List<String> report = new ArrayList<>();
    private long lastSecond;
    private int ticks;

    @Override
    public void onInitialize() {
        version = FabricLoader.getInstance().getModContainer("pvpmod").orElseThrow()
                .getMetadata().getVersion().getFriendlyString();
        configDir = FabricLoader.getInstance().getConfigDir().resolve("pvpmod");
        loadStartupConfig();

        ServerLifecycleEvents.SERVER_STARTED.register(this::started);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            stopping = true; // les déconnexions qui suivent ne sont pas volontaires
            save();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            rules = null;
            server = null;
        });
        // Les données sont écrites en même temps que le monde.
        ServerLifecycleEvents.BEFORE_SAVE.register((s, flush, force) -> save());
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> PvpCommands.register(dispatcher));
        ServerPlayerEvents.JOIN.register(this::join);
        ServerPlayerEvents.LEAVE.register(this::leave);
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, player, alive) -> respawn(player, alive));

        // L'ordre compte : la forge et le spawn refusent avant que l'arène n'enregistre un bloc.
        ForgeManager.register();
        SpawnManager.register();
        ArenaManager.register();
        CombatManager.register();
        DeathManager.register();
        FragmentManager.register();
    }

    /** Une configuration invalide arrête le démarrage : aucune donnée n'est touchée. */
    private void loadStartupConfig() {
        try {
            boolean empty = !Files.exists(configDir.resolve("general.json"));
            for (String name : List.of("pvpmod-common.toml", "primes-common.toml")) {
                Path old = configDir.resolveSibling(name);
                if (empty && Files.exists(old)) {
                    report.addAll(LegacyConfig.convert(old, configDir));
                    break;
                }
            }
            List<String> warnings = new ArrayList<>();
            config = ConfigStore.load(configDir, warnings);
            warnings.forEach(LOG::warn);
        } catch (IOException ex) {
            throw new UncheckedIOException("Impossible de lire config/pvpmod", ex);
        }
    }

    static List<String> reloadConfig() {
        try {
            List<String> warnings = new ArrayList<>();
            config = ConfigStore.load(configDir, warnings); // en cas d'erreur, l'ancienne reste active
            rules.c = config;
            return warnings;
        } catch (IOException ex) {
            throw new IllegalArgumentException("Lecture impossible : " + ex.getMessage());
        }
    }

    static void saveConfig(String section, String... keys) {
        try {
            ConfigStore.save(configDir, config, section, keys);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Réglage non enregistré : " + ex.getMessage());
        }
    }

    static ZoneId zone() { return ZoneId.of(config.general.timezone); }

    static Data data() { return rules.data; }

    private void started(MinecraftServer s) {
        server = s;
        stopping = false;
        // Hors du dossier du monde : les archives survivent à un remplacement du monde.
        Path folder = FabricLoader.getInstance().getGameDir().resolve("pvpmod");
        dataFile = folder.resolve("data.json");
        Path primesOnly = s.getWorldPath(LevelResource.ROOT).resolve("primes.json");
        Path source = !Files.exists(dataFile) && Files.exists(primesOnly) ? primesOnly : dataFile;
        try {
            boolean existed = Files.exists(source);
            Data data = Store.load(source);
            if (existed && data.platform == null) migrate(folder, source, data);
            data.platform = "fabric";
            rules = new Rules(data, config);
            if (!report.isEmpty()) {
                Files.createDirectories(folder);
                Files.write(folder.resolve("rapport-migration.txt"), report);
                report.forEach(LOG::info);
                report.clear();
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        lastSecond = System.currentTimeMillis();
        CombatManager.tracker.clearAll();
        SeasonManager.started();
        ArenaManager.started();
        save();
    }

    /** Sauvegarde de sécurité avant la première écriture par la version Fabric. */
    private void migrate(Path folder, Path source, Data d) throws IOException {
        Path backups = folder.resolve("backups");
        Files.createDirectories(backups);
        Path copy = backups.resolve("avant-fabric-" + System.currentTimeMillis() + ".json");
        Files.copy(source, copy);
        report.add("Données NeoForge reprises depuis " + source + " (copie : " + copy.getFileName() + ").");
        report.add(d.players.size() + " joueur(s), " + d.teams.size() + " équipe(s), " + d.history.size()
                + " manche(s), " + d.cooldowns.size() + " délai(s), " + d.pendingFragments.size()
                + " récompense(s) en attente, fabrication en cours : " + (d.craft != null));
        report.add("Inventaires, cœurs appliqués, fragments et tableaux sont des données vanilla lues par Minecraft.");
    }

    static void save() {
        if (rules == null) return;
        try {
            Store.save(dataFile, rules.data);
        } catch (IOException ex) {
            LOG.error("Impossible de sauvegarder les données PvP", ex);
        }
    }

    /** Sauvegarde immédiate des données ET des inventaires (objets consommés ou distribués). */
    static void saveAll() {
        save();
        server.getPlayerList().saveAll();
    }

    static Path dataFolder() { return dataFile.getParent(); }

    static void broadcast(String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal("[PvP] " + text), false);
    }

    static void tell(ServerPlayer p, String text) { p.sendSystemMessage(Component.literal(text)); }

    static ServerPlayer online(String id) { return server.getPlayerList().getPlayer(UUID.fromString(id)); }

    static boolean isAdmin(ServerPlayer p) { return p.hasPermissions(config.general.adminPermissionLevel); }

    private void tick(MinecraftServer s) {
        if (rules == null || stopping) return;
        ticks++;
        CombatManager.tick();
        FragmentManager.tick();
        ForgeManager.tick();
        if (ticks % 20 != 0) return;

        long now = System.currentTimeMillis();
        long delta = Math.min(now - lastSecond, 5000);
        lastSecond = now;
        Set<String> online = new HashSet<>();
        List<String> alive = new ArrayList<>();
        for (ServerPlayer p : new ArrayList<>(s.getPlayerList().getPlayers())) {
            String id = p.getStringUUID();
            online.add(id);
            HeartsManager.apply(p);
            rules.player(id).fragments = FragmentManager.count(p);
            RewardManager.runPendingCommands(p);
            if (p.isAlive()) {
                alive.add(id);
                RewardManager.deliver(p);
            }
        }
        rules.online = online;
        rules.addSurvival(alive, delta);
        RewardManager.spawnDrops();
        ArenaManager.second(delta);
        SeasonManager.second();
        Board.refresh();
        if (ticks % 600 == 0) save();
    }

    private void join(ServerPlayer p) {
        if (rules == null) return;
        if (p.isAlive()) DeathManager.forget(p);
        HeartsManager.apply(p);
        ArenaManager.onLogin(p);
        SeasonManager.onLogin(p);
    }

    /** Appelé sur le thread serveur, avant que le joueur soit sauvegardé. */
    private void leave(ServerPlayer p) {
        if (rules == null || stopping) return;
        CombatManager.onLogout(p);
        ForgeManager.onLogout(p);
        save();
    }

    private void respawn(ServerPlayer p, boolean fromEnd) {
        if (rules == null) return;
        DeathManager.forget(p);
        HeartsManager.apply(p);
        if (fromEnd) return;
        p.setHealth(p.getMaxHealth());
        // Vanilla protège 3 s après la réapparition : on l'annule.
        if (!config.combat.postDeathProtection) ((ServerPlayerAccessor) p).pvpmod$setSpawnInvulnerableTime(0);
    }
}
