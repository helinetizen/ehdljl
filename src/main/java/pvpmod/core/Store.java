package pvpmod.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.*;

public final class Store {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static Data load(Path file) throws IOException {
        if (!Files.exists(file)) return new Data();
        Data d = GSON.fromJson(Files.readString(file), Data.class);
        // Mieux vaut refuser de démarrer que d'écraser une sauvegarde illisible.
        if (d == null || d.version < 1 || d.version > Data.FORMAT) throw new IOException("Sauvegarde illisible : " + file);
        d.version = Data.FORMAT;
        return d;
    }

    /** Fichier temporaire puis remplacement atomique, pour survivre à un arrêt brutal. */
    public static void save(Path file, Data d) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, GSON.toJson(d));
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
