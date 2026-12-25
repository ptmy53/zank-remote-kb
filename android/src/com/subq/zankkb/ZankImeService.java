import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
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

public class ZankImeService extends AccessibilityService {
    private static final String TAG = "ZankKB";
    public static final int HTTP_PORT = 8765;
    public static final int RAW_PORT = 8766;
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final int MAX_BODY = 1 << 20;

    private final Handler main = new Handler(Looper.getMainLooper());
    private ServerSocket httpServer;
    private ServerSocket rawServer;
    private WindowManager wm;
    private View cursor;
    private WindowManager.LayoutParams cursorLp;
    private int cursorX = 300;
    private int cursorY = 300;
    private android.net.nsd.NsdManager nsdManager;
    private android.net.nsd.NsdManager.RegistrationListener nsdListener;

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        ensureServers();
        ensureCursor();
        registerNsd();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        closeQuietly(httpServer);
        closeQuietly(rawServer);
        httpServer = null;
        rawServer = null;
        unregisterNsd();
        removeCursor();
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

    private void ensureCursor() {
        main.post(new Runnable() {
            public void run() {
                if (cursor != null || wm != null) return;
                try {
                    wm = (WindowManager) getSystemService(WINDOW_SERVICE);
                    View v = new View(ZankImeService.this);
                    v.setBackgroundColor(Color.argb(220, 255, 64, 64));
                    int size = (int) (24 * getResources().getDisplayMetrics().density);
                    int type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
                    WindowManager.LayoutParams lp = new WindowManager.LayoutParams(size, size, type,
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                            PixelFormat.TRANSLUCENT);
                    lp.gravity = Gravity.TOP | Gravity.LEFT;
                    lp.x = cursorX;
                    lp.y = cursorY;
                    wm.addView(v, lp);
                    cursor = v;
                    cursorLp = lp;
                } catch (Throwable t) {
                    Log.w(TAG, "cursor overlay failed: " + t.getMessage());
                }
            }
        });
    }

    private void removeCursor() {
        main.post(new Runnable() {
            public void run() {
                try {
                    if (wm != null && cursor != null) wm.removeView(cursor);
                } catch (Throwable ignored) {}
                cursor = null;
                cursorLp = null;
                wm = null;
            }
        });
    }

    private void registerNsd() {
        try {
            nsdManager = (android.net.nsd.NsdManager) getSystemService(NSD_SERVICE);
            android.net.nsd.NsdServiceInfo info = new android.net.nsd.NsdServiceInfo();
            info.setServiceName("ZankKB-" + android.os.Build.MODEL);
            info.setServiceType("_zankkb._tcp.");
            info.setPort(HTTP_PORT);
            nsdListener = new android.net.nsd.NsdManager.RegistrationListener() {
                public void onServiceRegistered(android.net.nsd.NsdServiceInfo s) { Log.i(TAG, "NSD registered"); }
                public void onRegistrationFailed(android.net.nsd.NsdServiceInfo s, int e) { Log.w(TAG, "NSD reg failed " + e); }
                public void onServiceUnregistered(android.net.nsd.NsdServiceInfo s) { }
                public void onUnregistrationFailed(android.net.nsd.NsdServiceInfo s, int e) { }
            };
            nsdManager.registerService(info, android.net.nsd.NsdManager.PROTOCOL_DNS_SD, nsdListener);
        } catch (Throwable t) {
            Log.w(TAG, "NSD error: " + t.getMessage());
        }
    }

    private void unregisterNsd() {
        try {
            if (nsdManager != null && nsdListener != null) nsdManager.unregisterService(nsdListener);
        } catch (Throwable ignored) {}
        nsdListener = null;
        nsdManager = null;
    }

    private void moveCursor(final int dx, final int dy) {
        main.post(new Runnable() {
            public void run() {
                cursorX += dx;
                cursorY += dy;
                if (cursorX < 0) cursorX = 0;
                if (cursorY < 0) cursorY = 0;
                if (cursorLp != null && wm != null && cursor != null) {
                    cursorLp.x = cursorX;
                    cursorLp.y = cursorY;
                    try { wm.updateViewLayout(cursor, cursorLp); } catch (Throwable ignored) {}
                }
            }
        });
    }

    private void clickCursor() {
        main.post(new Runnable() {
            public void run() {
                if (Build.VERSION.SDK_INT < 24) return;
                Path path = new Path();
                path.moveTo(cursorX + 10, cursorY + 10);
                GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(path, 0, 50);
                GestureDescription gd = new GestureDescription.Builder().addStroke(stroke).build();
                dispatchGesture(gd, null, null);
            }
        });
    }

    private void commit(final String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        main.post(new Runnable() {
            public void run() {
                // Accessibility service: use ACTION_SET_TEXT on focused node
                try {
                    android.view.accessibility.AccessibilityNodeInfo node = getRootInActiveWindow();
                    if (node == null) return;
                    android.view.accessibility.AccessibilityNodeInfo focus = node.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT);
                    if (focus == null) focus = node.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
                    if (focus == null) { node.recycle(); return; }
                    android.os.Bundle b = new android.os.Bundle();
                    b.putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
                    focus.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, b);
                    focus.recycle();
                    node.recycle();
                } catch (Throwable t) {
                    Log.w(TAG, "commit failed: " + t.getMessage());
                }
            }
        });
    }

    private void sendKey(final int code) {
        main.post(new Runnable() {
            public void run() {
                // no InputConnection in AccessibilityService; simulate via global action when possible
                // but for keys use dispatchGesture is not right; use performGlobalAction for back/home
                try {
                    if (code == KeyEvent.KEYCODE_BACK) { performGlobalAction(GLOBAL_ACTION_BACK); return; }
                    if (code == KeyEvent.KEYCODE_HOME) { performGlobalAction(GLOBAL_ACTION_HOME); return; }
                } catch (Throwable ignored) {}
                // For DPAD/enter we can inject key events via shell is not possible; best effort: do nothing special
                // But many TV boxes will handle these via focus. For volume keys:
                try {
                    android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
                    if (am != null) {
                        if (code == KeyEvent.KEYCODE_VOLUME_UP) { am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_RAISE, android.media.AudioManager.FLAG_SHOW_UI); return; }
                        if (code == KeyEvent.KEYCODE_VOLUME_DOWN) { am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI); return; }
                    }
                } catch (Throwable ignored) {}
                // fallback: try to send via input connection if available (won't be in AccessibilityService) - skip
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
        HttpTask(Socket socket) { this.socket = socket; }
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
                    if (n >= 4 && sb.charAt(n - 4) == '\r' && sb.charAt(n - 3) == '\n' && sb.charAt(n - 2) == '\r' && sb.charAt(n - 1) == '\n') break;
                    if (n > 65536) break;
                }
                String head = sb.toString();
                String[] lines = head.split("\r?\n");
                if (lines.length == 0 || lines[0].isEmpty()) { respond(out, 400, "text/plain", "bad request"); return; }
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
                        try { contentLength = Integer.parseInt(lines[i].substring(colon + 1).trim()); } catch (NumberFormatException ignored) {}
                    }
                }
                if (contentLength < 0 || contentLength > MAX_BODY) { respond(out, 413, "text/plain", "too big"); return; }
                byte[] bodyBytes = new byte[contentLength];
                int read = 0;
                while (read < contentLength) {
                    int r = in.read(bodyBytes, read, contentLength - read);
                    if (r == -1) break;
                    read += r;
                }
                String body = new String(bodyBytes, 0, read, UTF8);

                if (path.equals("/") || path.equals("/index.html")) {
                    respond(out, 200, "text/html", readRawResource(com.subq.zankkb.R.raw.index));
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
                    if (code >= 0) sendKey(code);
                    respond(out, 200, "text/plain", "ok");
                } else if (path.equals("/mouse")) {
                    // query: dx,dy,click=1
                    String dxs = queryParam(query, "dx");
                    String dys = queryParam(query, "dy");
                    String clk = queryParam(query, "click");
                    try { if (!dxs.isEmpty() || !dys.isEmpty()) moveCursor(parseInt(dxs), parseInt(dys)); } catch (Throwable ignored) {}
                    if ("1".equals(clk) || "true".equals(clk)) clickCursor();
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
        RawTask(Socket socket) { this.socket = socket; }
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

    private static int parseInt(String s) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; }
    }

    private static int keyCodeFor(String k) {
        if (k == null) return -1;
        if (k.equals("enter")) return KeyEvent.KEYCODE_ENTER;
        if (k.equals("backspace")) return KeyEvent.KEYCODE_DEL;
        if (k.equals("tab")) return KeyEvent.KEYCODE_TAB;
        if (k.equals("back")) return KeyEvent.KEYCODE_BACK;
        if (k.equals("menu")) return KeyEvent.KEYCODE_MENU;
        if (k.equals("home")) return KeyEvent.KEYCODE_HOME;
        if (k.equals("ok") || k.equals("dpad_center")) return KeyEvent.KEYCODE_DPAD_CENTER;
        if (k.equals("up")) return KeyEvent.KEYCODE_DPAD_UP;
        if (k.equals("down")) return KeyEvent.KEYCODE_DPAD_DOWN;
        if (k.equals("left")) return KeyEvent.KEYCODE_DPAD_LEFT;
        if (k.equals("right")) return KeyEvent.KEYCODE_DPAD_RIGHT;
        if (k.equals("sound") || k.equals("volume_up")) return KeyEvent.KEYCODE_VOLUME_UP;
        if (k.equals("channel") || k.equals("volume_down")) return KeyEvent.KEYCODE_VOLUME_DOWN;
        if (k.equals("mute") || k.equals("volume_mute")) return KeyEvent.KEYCODE_VOLUME_MUTE;
        return -1;
    }

    private static String queryParam(String query, String name) {
        if (query == null || query.isEmpty()) return "";
        String[] parts = query.split("&");
        for (String part : parts) {
            int eq = part.indexOf('=');
            String k = eq >= 0 ? part.substring(0, eq) : part;
            String v = eq >= 0 ? part.substring(eq + 1) : "";
            if (k.equals(name)) {
                try { return URLDecoder.decode(v, "UTF-8"); } catch (Exception e) { return v; }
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
                + "Access-Control-Allow-Origin: *\r\n"
                + "Connection: close\r\n\r\n";
        out.write(headers.getBytes(UTF8));
        out.write(bytes);
        out.flush();
    }

    private static void closeQuietly(Object c) {
        if (c == null) return;
        try {
            if (c instanceof java.io.Closeable) ((java.io.Closeable) c).close();
            else if (c instanceof Socket) ((Socket) c).close();
            else if (c instanceof ServerSocket) ((ServerSocket) c).close();
        } catch (Throwable ignored) {}
    }
}
