package se.navet.popup;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.util.Base64;
import java.io.*;
import java.net.*;

/** Card background: a picture cropped to the rounded card, dimmed so that the text stays readable. */
class Backdrop extends Drawable {
    private final Bitmap picture;
    private final int dim, stroke, alpha;
    private final float radius, strokeWidth;

    Backdrop(Bitmap picture, int alpha, int dim, int stroke, float strokeWidth, float radius) {
        this.picture = picture; this.alpha = alpha; this.dim = dim; this.stroke = stroke;
        this.strokeWidth = strokeWidth; this.radius = radius;
    }

    @Override
    public void draw(Canvas canvas) {
        RectF r = new RectF(getBounds());
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        BitmapShader shader = new BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        float scale = Math.max(r.width() / picture.getWidth(), r.height() / picture.getHeight());
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate((r.width() - picture.getWidth() * scale) / 2, (r.height() - picture.getHeight() * scale) / 2);
        shader.setLocalMatrix(m);
        p.setShader(shader);
        p.setAlpha(alpha);
        canvas.drawRoundRect(r, radius, radius, p);
        p.setShader(null);
        p.setColor(dim);
        canvas.drawRoundRect(r, radius, radius, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(strokeWidth);
        p.setColor(stroke);
        r.inset(strokeWidth / 2, strokeWidth / 2);
        canvas.drawRoundRect(r, radius, radius, p);
    }

    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(ColorFilter f) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    /** Accepts http(s) addresses and data:image/...;base64 text. Call away from the main thread. */
    static Bitmap load(String source) throws IOException {
        byte[] data;
        if (source.startsWith("data:")) {
            data = Base64.decode(source.substring(source.indexOf(',') + 1), Base64.DEFAULT);
        } else {
            URLConnection raw = new URL(source).openConnection();
            if (!(raw instanceof HttpURLConnection)) throw new IOException("only http/https");
            raw.setConnectTimeout(8000);
            raw.setReadTimeout(15000);
            InputStream in = raw.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > 8000000) throw new IOException("too large");
            }
            in.close();
            data = out.toByteArray();
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        o.inSampleSize = 1;
        while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 1920) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeByteArray(data, 0, data.length, o);
    }
}
