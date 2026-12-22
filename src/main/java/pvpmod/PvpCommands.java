package pvpmod;

import net.minecraft.commands.arguments.DimensionArgument;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ColorArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import pvpmod.core.Data;
import pvpmod.core.Data.Team;
import pvpmod.core.Mechanics;
import pvpmod.core.Rules;
import pvpmod.core.Seasons;

/** Tout l'arbre /pvpmod, réservé aux administrateurs. */
final class PvpCommands {
    private interface Action { String run(CommandContext<CommandSourceStack> c) throws CommandSyntaxException; }
    private record Pending(Supplier<String> action, long until) {}
    private static final Map<String, Pending> pending = new HashMap<>();

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = literal("pvpmod").requires(s -> s.hasPermission(PvpMod.config.general.adminPermissionLevel));
        general(root);
        hearts(root);
        fragments(root);
        combat(root);
        spawn(root);
        forge(root);
        arena(root);
        season(root);
        teams(root);
        primes(root);
        dispatcher.register(root);
    }

    // ---------- Général ----------

    private static void general(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(run(literal("help"), c -> "Catégories : hearts, fragments, combat, spawn, forge, arena, season, "
                + "team, player, set, resetkills, survival, effective, points, addpoints, removepoints, resetpoints, "
                + "round, multiplier, display, status, version, reload, confirm. Appuie sur Tab pour la suite."));
        root.then(run(literal("status"), c -> "Manche " + rules().data.round + ", " + rules().data.teams.size()
                + " équipe(s)\n" + SeasonManager.info() + "\n" + ArenaManager.status() + "\nForge : "
                + ForgeManager.status() + "\n" + SpawnManager.info()));
        root.then(run(literal("version"), c -> "PvP Mod " + PvpMod.version));
        root.then(run(literal("reload"), c -> {
            var warnings = PvpMod.reloadConfig();
            c.getSource().getServer().getPlayerList().getPlayers().forEach(HeartsManager::apply);
            return "Configuration relue. " + (warnings.isEmpty() ? "" : String.join(" ; ", warnings));
        }));
        root.then(literal("confirm").executes(c -> {
            Pending p = pending.remove(c.getSource().getTextName());
            return reply(c, x -> {
                if (p == null || p.until < System.currentTimeMillis())
                    throw new IllegalArgumentException("Rien à confirmer.");
                return p.action.get();
            });
        }));
    }

    private static String confirm(CommandContext<CommandSourceStack> c, String what, Supplier<String> action) {
        pending.put(c.getSource().getTextName(), new Pending(action, System.currentTimeMillis() + 30_000));
        return what + " Tape /pvpmod confirm dans les 30 s.";
    }

    // ---------- Cœurs et fragments ----------

    private static void hearts(LiteralArgumentBuilder<CommandSourceStack> root) {
        var node = literal("hearts");
        node.then(literal("get").then(run(player("joueur"), c -> {
            String id = id(c);
            return name(id) + " : " + rules().player(id).hearts + " cœurs";
        })));
        for (String op : List.of("set", "add", "remove"))
            node.then(literal(op).then(player("joueur").then(run(integer("quantite", 0), c -> {
                String id = id(c);
                int current = rules().player(id).hearts, n = num(c, "quantite");
                HeartsManager.set(id, op.equals("set") ? n : op.equals("add") ? current + n : current - n);
                return name(id) + " : " + rules().player(id).hearts + " cœurs";
            }))));
        root.then(node);
    }

    private static void fragments(LiteralArgumentBuilder<CommandSourceStack> root) {
        var node = literal("fragments");
        node.then(literal("give").then(player("joueur").then(run(integer("quantite", 1), c -> {
            String id = id(c);
            int n = num(c, "quantite");
            ServerPlayer p = PvpMod.online(id);
            int added = p == null ? 0 : FragmentManager.insert(p, n);
            RewardManager.addPending(id, n - added);
            PvpMod.saveAll();
            return added + " donné(s), " + (n - added) + " mis en attente.";
        }))));
        node.then(literal("take").then(player("joueur").then(run(integer("quantite", 1), c -> {
            String id = id(c);
            int n = num(c, "quantite");
            ServerPlayer p = PvpMod.online(id);
            if (p == null && RewardManager.pending(id) < n)
                throw new IllegalArgumentException("Joueur hors ligne : seuls " + RewardManager.pending(id)
                        + " en attente peuvent être retirés.");
            int removed = p == null ? 0 : FragmentManager.remove(p, n);
            int fromPending = Math.min(n - removed, RewardManager.pending(id));
            RewardManager.setPending(id, RewardManager.pending(id) - fromPending);
            PvpMod.saveAll();
            return (removed + fromPending) + " fragment(s) retiré(s).";
        }))));
        node.then(literal("set").then(player("joueur").then(run(integer("quantite", 0), c -> {
            String id = id(c);
            ServerPlayer p = PvpMod.online(id);
            if (p == null) throw new IllegalArgumentException("Le joueur doit être connecté.");
            int n = num(c, "quantite"), have = FragmentManager.count(p);
            if (have > n) FragmentManager.remove(p, have - n);
            else RewardManager.addPending(id, n - have - FragmentManager.insert(p, n - have));
            PvpMod.saveAll();
            return name(id) + " : " + FragmentManager.count(p) + " en inventaire, " + RewardManager.pending(id) + " en attente.";
        }))));
        node.then(literal("info").then(run(player("joueur"), c -> {
            String id = id(c);
            ServerPlayer p = PvpMod.online(id);
            return name(id) + " : " + (p != null ? FragmentManager.count(p) + " en inventaire"
                    : rules().player(id).fragments + " à sa dernière connexion") + ", " + RewardManager.pending(id) + " en attente";
        })));
        node.then(literal("pending").then(run(player("joueur"), c -> "En attente : " + RewardManager.pending(id(c)))));
        node.then(literal("deliver").then(run(player("joueur"), c -> {
            ServerPlayer p = PvpMod.online(id(c));
            if (p == null || !p.isAlive()) throw new IllegalArgumentException("Le joueur doit être connecté et vivant.");
            return RewardManager.deliver(p) + " fragment(s) distribué(s).";
        })));
        root.then(node);
    }

    // ---------- Combat, spawn, forge ----------

    private static void combat(LiteralArgumentBuilder<CommandSourceStack> root) {
        var node = literal("combat");
        node.then(literal("info").then(run(player("joueur"), c -> "Marquage restant : "
                + CombatManager.tracker.remaining(id(c), System.currentTimeMillis()) / 1000 + " s")));
        node.then(literal("clear").then(run(player("joueur"), c -> {
            CombatManager.tracker.clear(id(c));
            return "Marquage supprimé.";
        })));
        node.then(literal("tag").then(player("joueur").then(run(integer("secondes", 1), c -> {
            CombatManager.tracker.tag(id(c), System.currentTimeMillis(), num(c, "secondes") * 1000L);
            return "Joueur marqué.";
        }))));
        node.then(literal("duration").then(run(argument("secondes", IntegerArgumentType.integer(1, 3600)), c -> {
            PvpMod.config.combat.combatTagSeconds = num(c, "secondes");
            PvpMod.saveConfig("combat", "combat_tag_seconds");
            return "Durée du marquage : " + num(c, "secondes") + " s";
        })));
        root.then(node);
    }

    private static void spawn(LiteralArgumentBuilder<CommandSourceStack> root) {
        var node = literal("spawn");
        node.then(run(literal("pos1"), c -> corner(c, 1)));
        node.then(run(literal("pos2"), c -> corner(c, 2)));
        node.then(run(literal("point"), c -> {
            rules().data.spawnPoint = here(c);
            return "Point de téléportation du spawn défini ici.";
        }));
        node.then(run(literal("info"), c -> SpawnManager.info()));
        node.then(run(literal("enable"), c -> {
            PvpMod.config.spawn.enabled = true;
            PvpMod.saveConfig("spawn", "enabled");
            return "Protection activée.";
        }));
        node.then(run(literal("disable"), c -> {
            PvpMod.config.spawn.enabled = false;
            PvpMod.saveConfig("spawn", "enabled");
            return "Protection désactivée.";
        }));
        node.then(run(literal("reset"), c -> confirm(c, "La zone du spawn sera supprimée.", () -> {
            SpawnManager.reset();
            return "Zone supprimée.";
        })));
        root.then(node);
    }

    private static String corner(CommandContext<CommandSourceStack> c, int which) {
        SpawnManager.setCorner(which, here(c));
        return "Position " + which + " définie. " + SpawnManager.info();
    }

    private static Data.Point here(CommandContext<CommandSourceStack> c) {
        BlockPos p = BlockPos.containing(c.getSource().getPosition());
        return new Data.Point(c.getSource().getLevel().dimension().location().toString(), p.getX(), p.getY(), p.getZ());
    }

    private static void forge(LiteralArgumentBuilder<CommandSourceStack> root) {
        var node = literal("forge");
        node.then(run(literal("set"), c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            if (rules().data.craft != null) throw new IllegalArgumentException("Annule d'abord la fabrication en cours.");
            if (!(p.pick(8, 1, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK)
                throw new IllegalArgumentException("Vise un bloc.");
            BlockPos at = hit.getBlockPos();
            if (SpawnManager.inside(p.level(), at) || ArenaManager.inside(p.level(), at))
                throw new IllegalArgumentException("La forge doit être hors du spawn et de l'arène.");
            var forge = PvpMod.config.forge;
            forge.dimension = p.level().dimension().location().toString();
            forge.x = at.getX();
            forge.y = at.getY();
            forge.z = at.getZ();
            forge.configured = true;
            PvpMod.saveConfig("forge", "configured", "dimension", "x", "y", "z");
            rules().data.forgeBlock = BuiltInRegistries.BLOCK.getKey(p.level().getBlockState(at).getBlock()).toString();
            return "Forge définie : " + rules().data.forgeBlock;
        }));
        node.then(run(literal("remove"), c -> {
            ForgeManager.cancel("forge supprimée");
            PvpMod.config.forge.configured = false;
            PvpMod.saveConfig("forge", "configured");
            return "Forge supprimée.";
        }));
        node.then(run(literal("info"), c -> !PvpMod.config.forge.configured ? "Forge non configurée."
                : "Forge en " + PvpMod.config.forge.x + " " + PvpMod.config.forge.y + " "
                + PvpMod.config.forge.z + " (" + PvpMod.config.forge.dimension + "). " + ForgeManager.recipe()));
        node.then(run(literal("status"), c -> ForgeManager.status()));
        node.then(run(literal("cancel"), c -> {
            ForgeManager.cancel("commande admin");
            return "Fait.";
        }).then(run(player("joueur"), c -> {
            var craft = rules().data.craft;
            if (craft == null || !craft.player.equals(id(c)))
                throw new IllegalArgumentException("Ce joueur ne fabrique rien.");
            ForgeManager.cancel("commande admin");
            return "Fabrication annulée.";
        })));
        node.then(literal("start").then(run(player("joueur"), c -> {
            String id = id(c);
            return confirm(c, "Lancer la forge pour " + name(id) + " (ses ingrédients seront consommés).", () -> {
                ServerPlayer p = PvpMod.online(id);
                if (p == null) throw new IllegalArgumentException("Joueur hors ligne.");
                ForgeManager.start(p);
                return "Fabrication lancée.";
            });
        })));
        node.then(literal("finish").then(run(player("joueur"), c -> {
            String id = id(c);
            return confirm(c, "Terminer la fabrication de " + name(id) + ".", () -> {
                var craft = rules().data.craft;
                if (craft == null || !craft.player.equals(id))
                    throw new IllegalArgumentException("Ce joueur ne fabrique rien.");
                ForgeManager.finish();
                return "Fabrication terminée.";
            });
        })));
        root.then(node);
    }

    // ---------- Arène ----------

    private static void arena(LiteralArgumentBuilder<CommandSourceStack> root) {
        var node = literal("arena");
        node.then(run(literal("center"), c -> {
            Data.Point at = here(c);
            checkArena(at.dimension(), new BlockPos(at.x(), at.y(), at.z()), PvpMod.config.arena.radius);
            ArenaManager.restore();
            var arena = PvpMod.config.arena;
            arena.dimension = at.dimension();
            arena.centerX = at.x();
            arena.centerY = at.y();
            arena.centerZ = at.z();
            arena.configured = true;
            PvpMod.saveConfig("arena", "configured", "dimension", "center_x", "center_y", "center_z");
            long first = System.currentTimeMillis() + PvpMod.config.arena.announceHoursBefore * 3_600_000L;
            PvpMod.config.arena.schedule.forEach(slot -> rules().data.arena.notBefore.put(slot, first));
            return "Centre de l'arène défini.";
        }));
        node.then(literal("dimension").then(run(argument("monde", DimensionArgument.dimension()), c -> {
            String dimension = DimensionArgument.getDimension(c, "monde").dimension().location().toString();
            var arena = PvpMod.config.arena;
            checkArena(dimension, ArenaManager.center(), arena.radius);
            ArenaManager.restore();
            arena.dimension = dimension;
            PvpMod.saveConfig("arena", "dimension");
            return "Dimension de l'arène : " + dimension;
        })));
        node.then(literal("radius").then(run(integer("valeur", 1), c -> {
            int r = num(c, "valeur");
            if (r > 1000) throw new IllegalArgumentException("Rayon maximum : 1000.");
            if (PvpMod.config.arena.configured) checkArena(PvpMod.config.arena.dimension, ArenaManager.center(), r);
            ArenaManager.restore();
            PvpMod.config.arena.radius = r;
            PvpMod.saveConfig("arena", "radius");
            return "Rayon : " + r;
        })));
        node.then(run(literal("info"), c -> !PvpMod.config.arena.configured ? "Arène non configurée."
                : "Centre " + ArenaManager.center().toShortString() + " (" + PvpMod.config.arena.dimension + "), rayon "
                + PvpMod.config.arena.radius + ", durée " + PvpMod.config.arena.durationMinutes + " min"));
        node.then(run(literal("open"), c -> {
            ArenaManager.open(PvpMod.config.arena.durationMinutes * 60_000L);
            return "Arène ouverte.";
        }));
        node.then(run(literal("close"), c -> {
            ArenaManager.close();
            return "Arène fermée.";
        }));
        node.then(run(literal("status"), c -> ArenaManager.status()));
        node.then(run(literal("restore"), c -> confirm(c, "Le terrain de l'arène sera restauré.",
                () -> ArenaManager.restore() + " bloc(s) restauré(s).")));

        var schedule = literal("schedule");
        schedule.then(literal("add").then(argument("jour", StringArgumentType.word())
                .then(run(argument("heure", StringArgumentType.greedyString()), c -> {
                    String slot = Mechanics.normalizeSlot(str(c, "jour"), str(c, "heure"));
                    var list = new ArrayList<>(PvpMod.config.arena.schedule);
                    if (list.contains(slot)) throw new IllegalArgumentException("Horaire déjà présent.");
                    if (list.size() >= PvpMod.config.arena.maximumEventsPerWeek)
                        throw new IllegalArgumentException("Maximum " + PvpMod.config.arena.maximumEventsPerWeek + " événements par semaine.");
                    list.add(slot);
                    PvpMod.config.arena.schedule = list;
                    PvpMod.saveConfig("arena", "schedule");
                    long first = System.currentTimeMillis() + PvpMod.config.arena.announceHoursBefore * 3_600_000L;
                    rules().data.arena.notBefore.put(slot, first);
                    return "Ajouté. Première ouverture : " + ArenaManager.date(Mechanics.next(slot, PvpMod.zone(), first));
                }))));
        schedule.then(literal("remove").then(argument("jour", StringArgumentType.word())
                .then(run(argument("heure", StringArgumentType.greedyString()), c -> {
                    String slot = Mechanics.normalizeSlot(str(c, "jour"), str(c, "heure"));
                    var list = new ArrayList<>(PvpMod.config.arena.schedule);
                    if (!list.remove(slot)) throw new IllegalArgumentException("Horaire introuvable.");
                    PvpMod.config.arena.schedule = list;
                    PvpMod.saveConfig("arena", "schedule");
                    return list.size() < PvpMod.config.arena.minimumEventsPerWeek ? "Supprimé. Attention : sous le minimum hebdomadaire."
                            : "Supprimé.";
                }))));
        schedule.then(run(literal("list"), c -> "Horaires : " + PvpMod.config.arena.schedule));
        node.then(schedule);

        var ores = literal("ores");
        ores.then(literal("add").then(run(block(), c -> ore(c, true))));
        ores.then(literal("remove").then(run(block(), c -> ore(c, false))));
        ores.then(run(literal("list"), c -> "Minerais autorisés : " + PvpMod.config.arena.allowedOres));
        node.then(ores);
        root.then(node);
    }

    /** L'arène ne doit contenir ni le point de téléportation du spawn ni la forge. */
    private static void checkArena(String dimension, BlockPos center, int radius) {
        if (rules().data.arena.open) throw new IllegalArgumentException("Ferme d'abord l'arène.");
        Data.Point s = rules().data.spawnPoint;
        String spawnDim = s == null ? "minecraft:overworld" : s.dimension();
        BlockPos spawn = s == null ? PvpMod.server.overworld().getSharedSpawnPos() : new BlockPos(s.x(), s.y(), s.z());
        if (dimension.equals(spawnDim) && ArenaManager.within(center, radius, spawn))
            throw new IllegalArgumentException("Le point du spawn serait dans l'arène (voir /pvpmod spawn point).");
        if (PvpMod.config.forge.configured && dimension.equals(PvpMod.config.forge.dimension)
                && ArenaManager.within(center, radius, new BlockPos(PvpMod.config.forge.x,
                PvpMod.config.forge.y, PvpMod.config.forge.z)))
            throw new IllegalArgumentException("La forge serait dans l'arène.");
    }

    private static String ore(CommandContext<CommandSourceStack> c, boolean add) {
        var id = ResourceLocationArgument.getId(c, "bloc");
        if (!BuiltInRegistries.BLOCK.containsKey(id)) throw new IllegalArgumentException("Bloc inconnu : " + id);
        var list = new ArrayList<>(PvpMod.config.arena.allowedOres);
        list.remove(id.toString());
        if (add) list.add(id.toString());
        PvpMod.config.arena.allowedOres = list;
        PvpMod.saveConfig("arena", "allowed_ores");
        return "Minerais autorisés : " + list;
    }

    // ---------- Saisons ----------

    private static void season(LiteralArgumentBuilder<CommandSourceStack> root) {
        var node = literal("season");
        node.then(run(literal("info"), c -> SeasonManager.info()));
        node.then(run(literal("history"), c -> archives()));
        node.then(run(literal("archive"), c -> archives()).then(run(integer("saison", 1), c -> rules().data.archives
                .stream().filter(a -> a.id == num(c, "saison")).findFirst()
                .map(a -> "Saison " + a.id + "\nVainqueurs : " + a.winners + "\n" + String.join("\n", a.teams.stream()
                        .map(t -> t.name() + " : " + t.wins() + " manche(s), "
                                + t.members().stream().map(m -> a.names.getOrDefault(m, "?")).toList()).toList()))
                .orElse("Saison inconnue."))));
        node.then(run(literal("leaderboard"), c -> {
            var lines = Seasons.leaderboard(rules().data);
            return lines.isEmpty() ? "Aucune saison archivée." : String.join("\n", lines);
        }));
        node.then(literal("extend").then(run(integer("jours", 1), c -> {
            if (!PvpMod.config.season.allowExtension) throw new IllegalArgumentException("Prolongation désactivée.");
            Seasons.extend(rules().data, num(c, "jours"), System.currentTimeMillis());
            return SeasonManager.info();
        })));
        node.then(run(literal("prepare-reset"), c -> SeasonManager.prepare()));
        node.then(literal("reset").then(run(literal("confirm"), c -> SeasonManager.reset())));
        root.then(node);
    }

    private static String archives() {
        var list = rules().data.archives;
        return list.isEmpty() ? "Aucune saison archivée." : String.join("\n", list.stream()
                .map(a -> "Saison " + a.id + " (" + ArenaManager.date(a.start) + " - " + ArenaManager.date(a.end)
                        + ") : " + a.winners + ", " + a.rounds.size() + " manche(s)").toList());
    }

    // ---------- Équipes ----------

    private static void teams(LiteralArgumentBuilder<CommandSourceStack> root) {
        var node = literal("team");
        node.then(literal("create").then(argument("nom", StringArgumentType.word())
                .then(run(argument("couleur", ColorArgument.color()), c -> create(c, List.of()))
                        .then(run(names(), c -> create(c, resolve(c)))))));
        node.then(literal("add").then(team().then(run(names(), c -> {
            List<String> ids = resolve(c);
            Team t = team(c);
            for (String id : ids)
                if (rules().teamOf(id) != null) throw new IllegalArgumentException(name(id) + " a déjà une équipe.");
            ids.forEach(id -> rules().addMember(t, id));
            return ids.size() + " joueur(s) ajouté(s).";
        }))));
        node.then(literal("move").then(player("joueur").then(run(team(), c -> {
            String id = id(c);
            rules().moveMember(team(c), id);
            return name(id) + " est maintenant dans " + team(c).name + ".";
        }))));
        node.then(literal("remove").then(team().then(run(player("joueur"), c -> {
            rules().removeMember(team(c), id(c));
            return "Joueur retiré.";
        }))));
        node.then(literal("delete").then(run(team(), c -> {
            Team t = team(c);
            return confirm(c, "L'équipe " + t.name + " sera supprimée.", () -> {
                rules().data.teams.remove(t.id);
                return "Équipe supprimée.";
            });
        })));
        node.then(literal("rename").then(team().then(run(argument("nom", StringArgumentType.word()), c -> {
            rules().rename(team(c), str(c, "nom"));
            return "Équipe renommée.";
        }))));
        node.then(literal("color").then(team().then(run(argument("couleur", ColorArgument.color()), c -> {
            team(c).color = color(c);
            return "Couleur modifiée.";
        }))));
        node.then(literal("info").then(run(team(), c -> info(team(c)))));
        node.then(run(literal("list"), c -> rules().data.teams.isEmpty() ? "Aucune équipe."
                : String.join("\n", rules().data.teams.values().stream().map(PvpCommands::info).toList())));
        root.then(node);
    }

    private static String create(CommandContext<CommandSourceStack> c, List<String> members) {
        Team t = rules().createTeam(str(c, "nom"), color(c), members);
        return "Équipe " + t.name + " créée (" + t.members.size() + " membre(s)).";
    }

    private static String info(Team t) {
        var members = t.members.stream()
                .map(id -> name(id) + (rules().online.contains(id) ? " (en ligne)" : " (hors ligne)")).toList();
        return t.name + " (" + t.color + ") : " + (members.isEmpty() ? "aucun membre" : String.join(", ", members))
                + " | score " + t.score + " | puissance " + rules().power(t) + " | victoires " + t.wins
                + " | x" + t.multiplier;
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> names() {
        return argument("joueurs", StringArgumentType.greedyString()).suggests((c, b) -> {
            int last = b.getRemaining().lastIndexOf(' ') + 1;
            return SharedSuggestionProvider.suggest(c.getSource().getOnlinePlayerNames(),
                    b.createOffset(b.getStart() + last));
        });
    }

    /** Pseudos séparés par des espaces, connectés ou non. */
    private static List<String> resolve(CommandContext<CommandSourceStack> c) {
        Set<String> ids = new LinkedHashSet<>();
        for (String name : str(c, "joueurs").trim().split("\\s+")) {
            GameProfile g = c.getSource().getServer().getProfileCache().get(name)
                    .orElseThrow(() -> new IllegalArgumentException("Joueur inconnu : " + name));
            rules().player(g.getId().toString()).name = g.getName();
            ids.add(g.getId().toString());
        }
        return new ArrayList<>(ids);
    }

    // ---------- Primes, points, manches ----------

    private static void primes(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(literal("player").then(run(player("joueur"), c -> {
            String id = id(c);
            return name(id) + " : prime " + rules().prime(id) + ", kills " + rules().player(id).victims.size()
                    + ", effective " + rules().effective(id);
        })));
        root.then(literal("set").then(player("joueur").then(run(number("valeur"), c -> {
            rules().setPrime(id(c), dbl(c));
            return "Prime modifiée (jusqu'à sa prochaine mort).";
        }))));
        root.then(literal("resetkills").then(run(player("joueur"), c -> {
            rules().player(id(c)).victims.clear();
            return "Série réinitialisée.";
        })));
        root.then(literal("survival").then(run(player("joueur"), c -> {
            String id = id(c);
            return "Bonus : " + rules().survivalBonus(id) + " (" + rules().player(id).survivalMs / 3_600_000 + " h)";
        })));
        root.then(literal("effective").then(run(player("joueur"), c -> "Prime effective : " + rules().effective(id(c)))));
        root.then(literal("points").then(run(team(), c -> team(c).name + " : " + team(c).score)));
        root.then(literal("addpoints").then(team().then(run(number("valeur"), c -> points(c, dbl(c))))));
        root.then(literal("removepoints").then(team().then(run(number("valeur"), c -> points(c, -dbl(c))))));
        root.then(run(literal("resetpoints"), c -> confirm(c, "Tous les scores seront remis à zéro.", () -> {
            rules().data.teams.values().forEach(t -> t.score = 0);
            return "Scores remis à zéro.";
        })));

        var round = literal("round");
        round.then(run(literal("info"), c -> "Manche " + rules().data.round + ", objectif " + PvpMod.config.rounds.targetPoints));
        round.then(literal("settarget").then(run(argument("valeur", DoubleArgumentType.doubleArg(1, 1_000_000)), c -> {
            PvpMod.config.rounds.targetPoints = dbl(c);
            PvpMod.saveConfig("rounds", "target_points");
            var win = rules().checkWin(System.currentTimeMillis());
            if (win != null) RewardManager.onRoundWin(win);
            return "Objectif : " + dbl(c);
        })));
        round.then(literal("finish").then(run(team(), c -> {
            RewardManager.onRoundWin(rules().finishRound(team(c), System.currentTimeMillis()));
            return "Manche terminée.";
        })));
        round.then(run(literal("history"), c -> rules().data.history.isEmpty() ? "Aucune manche terminée."
                : String.join("\n", rules().data.history.stream().skip(Math.max(0, rules().data.history.size() - 10))
                .map(h -> "Manche " + h.round() + " : " + h.teamName() + " (" + h.score() + ")").toList())));
        root.then(round);

        var multiplier = literal("multiplier");
        multiplier.then(literal("set").then(team().then(run(argument("valeur", DoubleArgumentType.doubleArg(1, 100)), c -> {
            team(c).multiplier = dbl(c);
            team(c).multiplierRounds = PvpMod.config.rounds.winnerPenaltyRounds;
            return "Multiplicateur : " + dbl(c);
        }))));
        multiplier.then(literal("reset").then(run(team(), c -> {
            team(c).multiplier = 1;
            team(c).multiplierRounds = 0;
            return "Multiplicateur supprimé.";
        })));
        multiplier.then(run(team(), c -> "Multiplicateur : " + team(c).multiplier));
        root.then(multiplier);

        root.then(literal("display").then(run(literal("here"), c -> {
            var pos = c.getSource().getPosition();
            var data = rules().data;
            data.boardDimension = c.getSource().getLevel().dimension().location().toString();
            data.boardX = pos.x;
            data.boardY = pos.y + 1;
            data.boardZ = pos.z;
            return "Tableau placé ici.";
        })));
    }

    private static String points(CommandContext<CommandSourceStack> c, double value) {
        Team t = team(c);
        var win = rules().addPoints(t, value, System.currentTimeMillis());
        if (win != null) RewardManager.onRoundWin(win);
        return "Score de " + t.name + " : " + t.score;
    }

    // ---------- Outils ----------

    private static Rules rules() { return PvpMod.rules; }

    private static int reply(CommandContext<CommandSourceStack> c, Action action) throws CommandSyntaxException {
        try {
            String message = action.run(c);
            c.getSource().sendSuccess(() -> Component.literal(message), false);
            PvpMod.save();
            return 1;
        } catch (IllegalArgumentException ex) {
            c.getSource().sendFailure(Component.literal(ex.getMessage()));
            return 0;
        }
    }

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T run(T node, Action action) {
        return node.executes(c -> reply(c, action));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, GameProfileArgument.Result> player(String name) {
        return argument(name, GameProfileArgument.gameProfile()).suggests((c, b) -> SharedSuggestionProvider.suggest(
                c.getSource().getOnlinePlayerNames(), b));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> team() {
        return argument("equipe", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(
                rules().data.teams.values().stream().map(t -> t.name), b));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, net.minecraft.resources.ResourceLocation> block() {
        return argument("bloc", ResourceLocationArgument.id()).suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                BuiltInRegistries.BLOCK.keySet(), b));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> integer(String name, int min) {
        return argument(name, IntegerArgumentType.integer(min, 100_000));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Double> number(String name) {
        return argument(name, DoubleArgumentType.doubleArg(0, 1_000_000));
    }

    private static List<String> ids(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        List<String> ids = new ArrayList<>();
        for (GameProfile g : GameProfileArgument.getGameProfiles(c, "joueur")) {
            rules().player(g.getId().toString()).name = g.getName();
            ids.add(g.getId().toString());
        }
        return ids;
    }

    private static String id(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        List<String> ids = ids(c);
        if (ids.size() != 1) throw new IllegalArgumentException("Choisis un seul joueur.");
        return ids.get(0);
    }

    private static String name(String id) { return rules().player(id).name; }
    private static String str(CommandContext<CommandSourceStack> c, String n) { return StringArgumentType.getString(c, n); }
    private static int num(CommandContext<CommandSourceStack> c, String n) { return IntegerArgumentType.getInteger(c, n); }
    private static double dbl(CommandContext<CommandSourceStack> c) { return DoubleArgumentType.getDouble(c, "valeur"); }
    private static String color(CommandContext<CommandSourceStack> c) { return ColorArgument.getColor(c, "couleur").getName(); }
    private static Team team(CommandContext<CommandSourceStack> c) { return rules().teamByName(str(c, "equipe")); }
}
