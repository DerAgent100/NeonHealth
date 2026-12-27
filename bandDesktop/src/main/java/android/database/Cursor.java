package android.database;

public interface Cursor extends AutoCloseable { boolean moveToFirst(); int getColumnIndex(String key); long getLong(int i); void close(); }
