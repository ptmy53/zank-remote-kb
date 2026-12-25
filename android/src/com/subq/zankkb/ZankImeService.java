package com.subq.zankkb;

import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.util.Locale;

public class ZankImeService extends InputMethodService {
    private static final String TAG = "ZankKB";
    public static final int HTTP_PORT = 8765;
    public static final int RAW_PORT = 8766;
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final int MAX_BODY = 1 << 20;

    private final Handler main = new Handler(Looper.getMainLooper());
    private ServerSocket httpServer;
    private ServerSocket rawServer;

    @Override
    public void onCreate() {
        super.onCreate();
        ensureServers();
    }

    @Override
    public void onStartInput(EditorInfo info, boolean restarting) {
        super.onStartInput(info, restarting);
        ensureServers();
    }

    @Override
    public void onDestroy() {
        closeQuietly(httpServer);
        closeQuietly(rawServer);
        httpServer = null;
        rawServer = null;
        super.onDestroy();
    }

    private synchronized void ensureServers() {
        if (httpServer == null || httpServer.isClosed()) {
            try {
                ServerSocket s = new ServerSocket();
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(HTTP_PORT));
                httpServer = s;
                startAccept(s, true);
                Log.i(TAG, "HTTP server on " + HTTP_PORT);
            } catch (IOException e) {
                Log.w(TAG, "http bind failed: " + e.getMessage());
            }
        }
        if (rawServer == null || rawServer.isClosed()) {
            try {
                ServerSocket s = new ServerSocket();
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(RAW_PORT));
                rawServer = s;
                startAccept(s, false);
                Log.i(TAG, "raw server on " + RAW_PORT);
            } catch (IOException e) {
                Log.w(TAG, "raw bind failed: " + e.getMessage());
            }
        }
    }

    private void startAccept(final ServerSocket server, final boolean http) {
        Thread t = new Thread(new Runnable() {
            public void run() {
                while (!server.isClosed()) {
                    try {
                        final Socket socket = server.accept();
                        Thread worker = new Thread(http ? new HttpTask(socket) : new RawTask(socket));
                        worker.setDaemon(true);
                        worker.start();
                    } catch (IOException e) {
                        break;
                    }
                }
            }
        }, http ? "zank-http-accept" : "zank-raw-accept");
        t.setDaemon(true);
        t.start();
    }

    private void commit(final String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        main.post(new Runnable() {
            public void run() {
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) {
                    ic.commitText(text, 1);
                }
            }
        });
    }

    private void sendKey(final int code) {
        main.post(new Runnable() {
            public void run() {
                InputConnection ic = getCurrentInputConnection();
                if (ic == null) {
                    return;
                }
                ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
                ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
            }
        });
    }

    private String readRawResource(int id) throws IOException {
        InputStream in = getResources().openRawResource(id);
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), UTF8);
        } finally {
            closeQuietly(in);
        }
    }

    private final class HttpTask implements Runnable {
        private final Socket socket;

        HttpTask(Socket socket) {
            this.socket = socket;
        }

        public void run() {
            try {
                socket.setSoTimeout(15000);
                InputStream in = socket.getInputStream();
                OutputStream out = socket.getOutputStream();

                StringBuilder sb = new StringBuilder();
                int c;
                while ((c = in.read()) != -1) {
                    sb.append((char) c);
                    int n = sb.length();
                    if (n >= 4 && sb.charAt(n - 4) == '\r' && sb.charAt(n - 3) == '\n'
                            && sb.charAt(n - 2) == '\r' && sb.charAt(n - 1) == '\n') {
                        break;
                    }
                    if (n >= 2 && sb.charAt(n - 2) == '\n' && sb.charAt(n - 1) == '\n') {
                        break;
                    }
                    if (n > 65536) {
                        break;
                    }
                }

                String head = sb.toString();
                String[] lines = head.split("\r?\n");
                if (lines.length == 0 || lines[0].isEmpty()) {
                    respond(out, 400, "text/plain", "bad request");
                    return;
                }
                String[] first = lines[0].split(" ");
                String method = first.length > 0 ? first[0] : "GET";
                String target = first.length > 1 ? first[1] : "/";
                int qi = target.indexOf('?');
                String path = qi >= 0 ? target.substring(0, qi) : target;
                String query = qi >= 0 ? target.substring(qi + 1) : "";

                int contentLength = 0;
                for (int i = 1; i < lines.length; i++) {
                    int colon = lines[i].indexOf(':');
                    if (colon > 0 && lines[i].substring(0, colon).trim().equalsIgnoreCase("content-length")) {
                        try {
                            contentLength = Integer.parseInt(lines[i].substring(colon + 1).trim());
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
                if (contentLength < 0 || contentLength > MAX_BODY) {
                    respond(out, 413, "text/plain", "too big");
                    return;
                }
                byte[] bodyBytes = new byte[contentLength];
                int read = 0;
                while (read < contentLength) {
                    int r = in.read(bodyBytes, read, contentLength - read);
                    if (r == -1) {
                        break;
                    }
                    read += r;
                }
                String body = new String(bodyBytes, 0, read, UTF8);

                if (path.equals("/") || path.equals("/index.html")) {
                    respond(out, 200, "text/html", readRawResource(R.raw.index));
                } else if (path.equals("/health")) {
                    respond(out, 200, "text/plain", "ok");
                } else if (method.equals("POST") && path.equals("/send")) {
                    commit(body);
                    respond(out, 200, "text/plain", "ok");
                } else if (method.equals("GET") && path.equals("/send")) {
                    commit(queryParam(query, "text"));
                    respond(out, 200, "text/plain", "ok");
                } else if (method.equals("POST") && path.equals("/key")) {
                    String k = body.trim().toLowerCase(Locale.US);
                    int code = keyCodeFor(k);
                    if (code >= 0) {
                        sendKey(code);
                    }
                    respond(out, 200, "text/plain", "ok");
                } else {
                    respond(out, 404, "text/plain", "not found");
                }
            } catch (IOException e) {
                Log.w(TAG, "http error: " + e.getMessage());
            } finally {
                closeQuietly(socket);
            }
        }
    }

    private final class RawTask implements Runnable {
        private final Socket socket;

        RawTask(Socket socket) {
            this.socket = socket;
        }

        public void run() {
            try {
                BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), UTF8));
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.equals("__ENTER__")) {
                        sendKey(KeyEvent.KEYCODE_ENTER);
                    } else if (line.equals("__BACKSPACE__")) {
                        sendKey(KeyEvent.KEYCODE_DEL);
                    } else {
                        commit(line);
                    }
                }
            } catch (IOException e) {
                Log.w(TAG, "raw error: " + e.getMessage());
            } finally {
                closeQuietly(socket);
            }
        }
    }

    private static int keyCodeFor(String k) {
        if (k == null) return -1;
        switch (k) {
            case "enter": return KeyEvent.KEYCODE_ENTER;
            case "backspace": return KeyEvent.KEYCODE_DEL;
            case "tab": return KeyEvent.KEYCODE_TAB;
            case "back": return KeyEvent.KEYCODE_BACK;
            case "menu": return KeyEvent.KEYCODE_MENU;
            case "ok": return KeyEvent.KEYCODE_DPAD_CENTER;
            case "up": return KeyEvent.KEYCODE_DPAD_UP;
            case "down": return KeyEvent.KEYCODE_DPAD_DOWN;
            case "left": return KeyEvent.KEYCODE_DPAD_LEFT;
            case "right": return KeyEvent.KEYCODE_DPAD_RIGHT;
            case "sound": return KeyEvent.KEYCODE_VOLUME_UP;
            case "channel": return KeyEvent.KEYCODE_VOLUME_DOWN;
            default: return -1;
        }
    }

    private static String queryParam(String query, String name) {
        if (query == null || query.isEmpty()) {
            return "";
        }
        String[] parts = query.split("&");
        for (String part : parts) {
            int eq = part.indexOf('=');
            String k = eq >= 0 ? part.substring(0, eq) : part;
            String v = eq >= 0 ? part.substring(eq + 1) : "";
            if (k.equals(name)) {
                try {
                    return URLDecoder.decode(v, "UTF-8");
                } catch (Exception e) {
                    return v;
                }
            }
        }
        return "";
    }

    private static void respond(OutputStream out, int code, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(UTF8);
        String status = code == 200 ? "OK" : (code == 404 ? "Not Found" : "Error");
        String headers = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Type: " + type + "; charset=utf-8\r\n"
                + "Content-Length: " + bytes.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
        out.write(headers.getBytes(UTF8));
        out.write(bytes);
        out.flush();
    }

    private static void closeQuietly(java.io.Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (IOException ignored) {
            }
        }
    }
}

