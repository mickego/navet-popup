package se.navet.popup.tasker;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.util.Base64;
import java.io.*;

/** Keeps a small copy of a chosen picture in the plugin, so that no storage permission is needed. */
final class Picture {
    static String save(Context c, Uri uri) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        decode(c, uri, o);
        o.inSampleSize = 1;
        while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 1600) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        Bitmap b = decode(c, uri, o);
        if (b == null) throw new IOException("not a picture");
        float scale = Math.min(1f, 800f / Math.max(b.getWidth(), b.getHeight()));
        b = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * scale)),
                Math.max(1, Math.round(b.getHeight() * scale)), true);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // The TV accepts 256 kB, so lower the quality until the picture fits well inside that.
        for (int quality = 80; quality >= 30; quality -= 10) {
            out.reset();
            b.compress(Bitmap.CompressFormat.JPEG, quality, out);
            if (out.size() < 120000) break;
        }
        String name = "bg_" + System.currentTimeMillis() + ".jpg";
        FileOutputStream f = c.openFileOutput(name, Context.MODE_PRIVATE);
        f.write(out.toByteArray());
        f.close();
        return name;
    }

    private static Bitmap decode(Context c, Uri uri, BitmapFactory.Options o) throws IOException {
        InputStream in = c.getContentResolver().openInputStream(uri);
        try { return BitmapFactory.decodeStream(in, null, o); }
        finally { in.close(); }
    }

    static String dataUri(Context c, String name) throws IOException {
        if (name.isEmpty()) return "";
        InputStream in = c.openFileInput(name);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }
}
