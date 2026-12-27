package android.content;

import java.util.concurrent.ConcurrentHashMap;
import java.io.File;

public class Context {
    public static final int MODE_PRIVATE = 0;
    private final File dir;
    private final ConcurrentHashMap<String, SharedPreferences> prefs = new ConcurrentHashMap<>();
    public Context(File dir) { this.dir = dir; }
    public Context getApplicationContext() { return this; }
    public String getString(int resource) { return Integer.toString(resource); }
    public SharedPreferences getSharedPreferences(String name, int mode) {
        if (!name.matches("[a-zA-Z0-9_:.-]+")) throw new IllegalArgumentException();
        return prefs.computeIfAbsent(name, n -> new SharedPreferences(new File(dir, n.replace(':','_') + ".properties")));
    }
    public ContentResolver getContentResolver() { throw new UnsupportedOperationException("Android-URI am PC"); }
    public interface ContentResolver {
        java.io.InputStream openInputStream(android.net.Uri uri);
        android.database.Cursor query(android.net.Uri uri, Object a, Object b, Object c, Object d);
    }
}
