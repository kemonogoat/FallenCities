package com.fallencities;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

/**
 * Archivos que vienen dentro del jar, en /incluido/<carpeta> (trains, stations, vehicles, packs). Salen de la carpeta local
 * incluido/, que no está en el repositorio: sin ella el mod compila y funciona igual, pero no trae modelos.
 * Uno del mismo nombre en config/fallencities/<carpeta> tiene prioridad.
 */
public final class Incluido {
    /** Archivos con esa extensión, por nombre en minúsculas y sin ella, en orden alfabético. */
    public static Map<String, Path> files(String dir, String ext) {
        Map<String, Path> m = new TreeMap<>();
        for (Path d : new Path[]{inside(dir), config(dir)}) {
            if (d == null || !Files.isDirectory(d)) continue;
            try (var l = Files.list(d)) {
                for (Path p : (Iterable<Path>) l.sorted()::iterator) {
                    String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                    if (n.endsWith(ext) && Files.isRegularFile(p)) m.put(n.substring(0, n.length() - ext.length()), p);
                }
            } catch (IOException | RuntimeException e) { FallenCities.LOG.warn("[FallenCities] carpeta ilegible: {}", d, e); }
        }
        return m;
    }

    /** Un archivo concreto: el de config si está y, si no, el del jar. Null si no hay ninguno. */
    public static Path file(String dir, String name) {
        Path p = config(dir).resolve(name);
        if (Files.isRegularFile(p)) return p;
        p = inside(dir);
        return p != null && Files.isRegularFile(p.resolve(name)) ? p.resolve(name) : null;
    }

    /** Todas las copias de un archivo de ajustes: primero la del jar y después la de config, que se lee encima. */
    public static java.util.List<Path> layers(String dir, String name) {
        java.util.List<Path> l = new java.util.ArrayList<>();
        for (Path d : new Path[]{inside(dir), config(dir)}) if (d != null && Files.isRegularFile(d.resolve(name))) l.add(d.resolve(name));
        return l;
    }

    /** El mismo archivo en el disco, para lo que no sabe leer dentro de un jar (ZipFile): se copia una vez y se reutiliza. */
    public static Path real(Path p) throws IOException {
        if (p.getFileSystem() == FileSystems.getDefault()) return p;
        Path o = FMLPaths.GAMEDIR.get().resolve(".cache/fallencities").resolve(p.getFileName().toString());
        Files.createDirectories(o.getParent());
        if (Files.isRegularFile(o) && Files.mismatch(p, o) < 0) return o;
        Path t = Files.createTempFile(o.getParent(), "fc", ".tmp");
        try (var in = Files.newInputStream(p)) { Files.copy(in, t, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
        return Files.move(t, o, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private static Path config(String dir) { return FMLPaths.CONFIGDIR.get().resolve("fallencities").resolve(dir); }

    private static Path inside(String dir) {
        try { return ModList.get().getModFileById("fallencities").getFile().findResource("incluido", dir); }
        catch (RuntimeException e) { FallenCities.LOG.warn("[FallenCities] no se pudo abrir el jar del mod", e); return null; }
    }

    private Incluido() {}
}
