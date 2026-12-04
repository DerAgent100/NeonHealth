/*  NeonHealth – Ersatzklasse (Shim) für Gadgetbridge-Infrastruktur, eigener Code.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.util;

import android.content.Context;
import android.net.Uri;

import java.io.IOException;
import java.io.InputStream;

/** Liest eine lokale Datei (Android-Dateiauswahl, content://-URI) als Bytequelle für den Datei-Upload ans Band. */
public class UriHelper {
    private final Context context;
    private final Uri uri;

    private UriHelper(Context context, Uri uri) { this.context = context; this.uri = uri; }

    public static UriHelper get(Uri uri, Context context) { return new UriHelper(context, uri); }

    public InputStream openInputStream() throws IOException {
        InputStream in = context.getContentResolver().openInputStream(uri);
        if (in == null) throw new IOException("Datei nicht lesbar: " + uri);
        return in;
    }

    public long getFileSize() {
        try (android.database.Cursor c = context.getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(android.provider.OpenableColumns.SIZE);
                if (idx >= 0) return c.getLong(idx);
            }
        } catch (Exception ignored) {}
        try (InputStream in = openInputStream()) {
            long n = 0; byte[] buf = new byte[8192]; int k;
            while ((k = in.read(buf)) != -1) n += k;
            return n;
        } catch (IOException e) { return -1; }
    }
}
