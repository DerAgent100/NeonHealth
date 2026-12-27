package android.content;

import java.util.*;
import java.nio.file.*;
import java.io.*;

public final class SharedPreferences {
    private final Properties data = new Properties();
    private final Path file;
    SharedPreferences(File f) {
        file = f.toPath();
        if (f.exists()) try (var in = Files.newInputStream(file)) { data.load(in); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }
    public boolean contains(String key) { return data.containsKey(key); }
    public Map<String, String> getAll() {
        var result = new HashMap<String, String>();
        for (String key : data.stringPropertyNames()) result.put(key, data.getProperty(key));
        return result;
    }
    public String getString(String k, String def) { return data.getProperty(k, def); }
    public int getInt(String k, int def) { return Integer.parseInt(getString(k, Integer.toString(def))); }
    public boolean getBoolean(String k, boolean def) { return Boolean.parseBoolean(getString(k, Boolean.toString(def))); }
    public Editor edit() { return new Editor(); }
    public final class Editor {
        private final HashMap<String,String> batch = new HashMap<>();
        private boolean clear;
        public Editor putString(String k, String v) { batch.put(k, v); return this; }
        public Editor putBoolean(String k, boolean v) { return putString(k, Boolean.toString(v)); }
        public Editor putInt(String k, int v) { return putString(k, Integer.toString(v)); }
        public Editor remove(String key) { return putString(key, null); }
        public Editor clear() { clear = true; return this; }
        public void apply() {
            synchronized (data) {
                if (clear) data.clear();
                batch.forEach((k,v) -> { if (v == null) data.remove(k); else data.setProperty(k,v); });
                try {
                    Files.createDirectories(file.getParent());
                    Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
                    try (var out = Files.newOutputStream(tmp)) { data.store(out, null); }
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException e) { throw new UncheckedIOException(e); }
            }
        }
    }
}
