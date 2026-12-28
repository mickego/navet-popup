package se.navet.popup;

import java.io.*;
import java.net.*;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.util.concurrent.*;

/** Very small HTTP/1.1 server. Pure Java so it can be tested on a PC. */
public class HttpServer {
    public interface Handler {
        /** Returns the JSON response body, or null for "not found". */
        String handle(String method, String path, String body) throws Exception;
    }
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final int MAX_BODY = 256 * 1024;
    private final int port;
    private final String token;
    private final Handler handler;
    private ServerSocket socket;
    private final ExecutorService pool = Executors.newFixedThreadPool(4);

    public HttpServer(int port, String token, Handler handler) {
        this.port = port; this.token = token; this.handler = handler;
    }

    public void start() throws IOException {
        socket = new ServerSocket();
        socket.setReuseAddress(true);
        socket.bind(new InetSocketAddress(port));
        new Thread(new Runnable() {
            public void run() {
                while (!socket.isClosed()) {
                    try {
                        final Socket s = socket.accept();
                        pool.execute(new Runnable() { public void run() { serve(s); } });
                    } catch (IOException e) { /* closed */ }
                }
            }
        }, "navet-http").start();
    }

    public void stop() {
        try { socket.close(); } catch (Exception ignored) { }
        pool.shutdownNow();
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1 && c != '\n') {
            if (c != '\r') b.write(c);
            if (b.size() > 8192) throw new IOException("header too long");
        }
        return new String(b.toByteArray(), UTF8);
    }

    private static byte[] readChunked(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DataInputStream data = new DataInputStream(in);
        while (true) {
            int size = Integer.parseInt(readLine(in).split(";")[0].trim(), 16);
            if (size == 0) return out.toByteArray();
            if (size < 0 || size > MAX_BODY - out.size()) throw new IOException("too large");
            byte[] chunk = new byte[size];
            data.readFully(chunk);
            out.write(chunk);
            readLine(in);
        }
    }

    private void serve(Socket s) {
        try {
            s.setSoTimeout(5000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            String[] first = readLine(in).split(" ");
            if (first.length < 2) return;
            int length = 0; String given = ""; String line; boolean chunked = false;
            int headers = 0;
            while (!(line = readLine(in)).isEmpty()) {
                if (++headers > 100) return;
                int i = line.indexOf(':');
                if (i < 0) continue;
                String k = line.substring(0, i).trim(), v = line.substring(i + 1).trim();
                if (k.equalsIgnoreCase("Content-Length")) length = Integer.parseInt(v);
                if (k.equalsIgnoreCase("X-Navet-Token")) given = v;
                if (k.equalsIgnoreCase("Transfer-Encoding")) chunked = v.toLowerCase().contains("chunked");
            }
            if (!MessageDigest.isEqual(given.getBytes(UTF8), token.getBytes(UTF8))) {
                reply(s, "401 Unauthorized", "{\"error\":\"unauthorized\"}"); return;
            }
            if (length < 0 || length > MAX_BODY) { reply(s, "413 Payload Too Large", "{\"error\":\"too large\"}"); return; }
            byte[] body;
            if (chunked) body = readChunked(in);
            else {
                body = new byte[length];
                new DataInputStream(in).readFully(body);
            }
            try {
                String out = handler.handle(first[0], first[1], new String(body, UTF8));
                if (out == null) reply(s, "404 Not Found", "{\"error\":\"not found\"}");
                else reply(s, "200 OK", out);
            } catch (Exception e) {
                reply(s, "400 Bad Request", "{\"error\":\"bad request\"}");
            }
        } catch (Exception ignored) {
        } finally {
            try { s.close(); } catch (IOException ignored) { }
        }
    }

    private void reply(Socket s, String status, String body) throws IOException {
        byte[] b = body.getBytes(UTF8);
        OutputStream o = s.getOutputStream();
        o.write(("HTTP/1.1 " + status + "\r\nContent-Type: application/json\r\nContent-Length: " + b.length
                + "\r\nConnection: close\r\n\r\n").getBytes(UTF8));
        o.write(b);
        o.flush();
    }
}
