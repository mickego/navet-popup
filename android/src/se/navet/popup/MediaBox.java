package se.navet.popup;

import android.content.Context;
import android.graphics.*;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;

/** Picture, MJPEG stream or video (HLS / RTSP / MP4) inside a popup. */
class MediaBox extends FrameLayout {
    private volatile boolean stopped;
    private volatile HttpURLConnection live;
    private MediaPlayer player;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final TextView status;

    MediaBox(Context c) {
        super(c);
        setBackgroundColor(Color.BLACK);
        status = new TextView(c);
        status.setTextColor(0xffaaaaaa);
        status.setText("\u2026");
        addView(status, new LayoutParams(-2, -2, Gravity.CENTER));
    }

    private ImageView imageView() {
        ImageView v = new ImageView(getContext());
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        addView(v, new LayoutParams(-1, -1));
        return v;
    }

    private HttpURLConnection open(String url) throws IOException {
        URLConnection raw = new URL(url).openConnection();
        if (!(raw instanceof HttpURLConnection)) throw new IOException("only http/https");
        HttpURLConnection h = (HttpURLConnection) raw;
        h.setConnectTimeout(8000);
        h.setReadTimeout(15000);
        if (h.getResponseCode() != 200) throw new IOException("HTTP " + h.getResponseCode());
        return h;
    }

    private void show(final ImageView v, final Bitmap b) {
        main.post(new Runnable() { public void run() {
            if (!stopped && b != null) { v.setImageBitmap(b); status.setVisibility(GONE); }
        }});
    }

    private void fail(final Exception e) {
        main.post(new Runnable() { public void run() {
            if (!stopped) { status.setVisibility(VISIBLE); status.setText("\u26A0 " + e.getClass().getSimpleName()); status.bringToFront(); }
        }});
    }

    /** Decodes with down-scaling so large camera pictures do not exhaust the memory. */
    private static Bitmap decode(byte[] d, int len) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(d, 0, len, o);
        o.inSampleSize = 1;
        while (o.outWidth / o.inSampleSize > 1920) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeByteArray(d, 0, len, o);
    }

    void image(final String url, final int refreshSeconds) {
        final ImageView v = imageView();
        new Thread() { public void run() {
            do {
                try {
                    HttpURLConnection h = open(url);
                    InputStream in = h.getInputStream();
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[16384]; int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        if (out.size() > 12000000) throw new IOException("too large");
                    }
                    in.close();
                    show(v, decode(out.toByteArray(), out.size()));
                } catch (Exception e) { fail(e); }
                for (int i = 0; i < refreshSeconds * 10 && !stopped; i++)
                    try { Thread.sleep(100); } catch (InterruptedException e) { return; }
            } while (refreshSeconds > 0 && !stopped);
        }}.start();
    }

    void mjpeg(final String url) {
        final ImageView v = imageView();
        new Thread() { public void run() {
            try {
                live = open(url);
                InputStream in = new BufferedInputStream(live.getInputStream(), 65536);
                ByteArrayOutputStream frame = new ByteArrayOutputStream();
                int prev = 0, c; boolean inside = false; long last = 0;
                // Cut out every JPEG between its start (FFD8) and end (FFD9) markers.
                while (!stopped && (c = in.read()) != -1) {
                    if (inside) {
                        frame.write(c);
                        if (prev == 0xFF && c == 0xD9) {
                            inside = false;
                            long now = System.currentTimeMillis();
                            if (now - last >= 66) { // max ~15 fps
                                last = now;
                                byte[] d = frame.toByteArray();
                                show(v, decode(d, d.length));
                            }
                        }
                        if (frame.size() > 8000000) inside = false;
                    } else if (prev == 0xFF && c == 0xD8) {
                        inside = true; frame.reset(); frame.write(0xFF); frame.write(0xD8);
                    }
                    prev = c;
                }
            } catch (Exception e) { fail(e); }
            finally { if (live != null) live.disconnect(); }
        }}.start();
    }

    void video(final String url, final boolean mute, final String fallback) {
        final TextureView t = new TextureView(getContext());
        addView(t, new LayoutParams(-1, -1));
        t.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) {
                try {
                    player = new MediaPlayer();
                    player.setSurface(new Surface(s));
                    player.setDataSource(getContext(), Uri.parse(url));
                    if (mute) player.setVolume(0, 0);
                    player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                        public void onPrepared(MediaPlayer p) { status.setVisibility(GONE); p.start(); }
                    });
                    player.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                        public boolean onError(MediaPlayer p, int what, int extra) {
                            if (!fallback.isEmpty()) { removeView(t); mjpeg(fallback); }
                            else fail(new IOException("video " + what));
                            return true;
                        }
                    });
                    player.prepareAsync();
                } catch (Exception e) { fail(e); }
            }
            public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) { }
            public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { release(); return true; }
            public void onSurfaceTextureUpdated(SurfaceTexture s) { }
        });
    }

    void release() {
        stopped = true;
        if (player != null) {
            try { player.release(); } catch (Exception ignored) { }
            player = null;
        }
        final HttpURLConnection h = live;
        if (h != null) new Thread() { public void run() { h.disconnect(); } }.start();
    }
}
