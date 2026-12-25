package com.subq.zankkb;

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
    private ServerSocket zankTcpServer;
    private java.net.DatagramSocket zankUdpServer;
    private WindowManager wm;
    private View cursor;
    private WindowManager.LayoutParams cursorLp;
    private int cursorX = 300;
    private int cursorY = 300;
    private android.net.nsd.NsdManager nsdManager;
    private android.net.nsd.NsdManager.RegistrationListener nsdListener;
    private final Runnable hideCursorRunnable = new Runnable() {
        public void run() { if (cursor != null) cursor.setVisibility(View.GONE); }
    };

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
        closeQuietly(zankTcpServer);
        if (zankUdpServer != null) { try { zankUdpServer.close(); } catch (Throwable ignored) {} }
        httpServer = null;
        rawServer = null;
        zankTcpServer = null;
        zankUdpServer = null;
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
        if (zankTcpServer == null || zankTcpServer.isClosed()) {
            try {
                ServerSocket s = new ServerSocket();
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(5555));
                zankTcpServer = s;
                startZankTcpAccept(s);
                Log.i(TAG, "zank tcp on 5555");
            } catch (IOException e) {
                Log.w(TAG, "zank tcp bind failed: " + e.getMessage());
            }
        }
        if (zankUdpServer == null || zankUdpServer.isClosed()) {
            try {
                java.net.DatagramSocket s = new java.net.DatagramSocket(null);
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(5554));
                zankUdpServer = s;
                startZankUdp(s);
                Log.i(TAG, "zank udp on 5554");
            } catch (IOException e) {
                Log.w(TAG, "zank udp bind failed: " + e.getMessage());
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
                    final int size = (int) (28 * getResources().getDisplayMetrics().density);
                    android.widget.ImageView v = new android.widget.ImageView(ZankImeService.this);
                    android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
                    android.graphics.Canvas cv = new android.graphics.Canvas(bm);
                    android.graphics.Paint p = new android.graphics.Paint();
                    p.setAntiAlias(true);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    p.setColor(Color.WHITE);
                    android.graphics.Path path = new android.graphics.Path();
                    path.moveTo(size*0.15f, size*0.05f);
                    path.lineTo(size*0.15f, size*0.85f);
                    path.lineTo(size*0.38f, size*0.62f);
                    path.lineTo(size*0.58f, size*0.95f);
                    path.lineTo(size*0.72f, size*0.88f);
                    path.lineTo(size*0.52f, size*0.56f);
                    path.lineTo(size*0.82f, size*0.56f);
                    path.close();
                    cv.drawPath(path, p);
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeWidth(Math.max(2f, size*0.05f));
                    p.setColor(Color.BLACK);
                    cv.drawPath(path, p);
                    v.setImageBitmap(bm);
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
                    cursor.setVisibility(View.GONE);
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

    private void showCursor() {
        if (cursor == null) return;
        cursor.setVisibility(View.VISIBLE);
        main.removeCallbacks(hideCursorRunnable);
        main.postDelayed(hideCursorRunnable, 10000);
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
                showCursor();
            }
        });
    }

    private void clickCursor() {
        main.post(new Runnable() {
            public void run() {
                showCursor();
                if (Build.VERSION.SDK_INT < 24) return;
                Path path = new Path();
                float x = cursorX + 10;
                float y = cursorY + 10;
                path.moveTo(x, y);
                GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(path, 0, 80);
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
                boolean ok = false;
                try {
                    android.view.accessibility.AccessibilityNodeInfo node = findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT);
                    if (node != null) {
                        android.view.accessibility.AccessibilityNodeInfo target = node;
                        if (node.getChildCount() > 0) {
                            android.view.accessibility.AccessibilityNodeInfo child = node.getChild(0);
                            if (child != null) target = child;
                        }
                        android.os.Bundle b = new android.os.Bundle();
                        b.putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
                        ok = target.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, b);
                        Log.i(TAG, "setText ok=" + ok + " len=" + text.length());
                        try { if (target != node) target.recycle(); node.recycle(); } catch (Throwable ignored) {}
                    } else {
                        Log.w(TAG, "No focused input node");
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "commit failed: " + t.getMessage());
                }
                if (!ok) {
                    ok = pasteFallback(text);
                }
                if (!ok) {
                    try {
                        ZankInputMethod.pendingText = text;
                        ZankInputMethod inst = ZankInputMethod.instance;
                        if (inst != null) {
                            final ZankInputMethod im = inst;
                            im.flushPending();
                            ok = true;
                            Log.i(TAG, "IME commit queued/done");
                        }
                    } catch (Throwable ignored) {}
                }
                if (!ok) {
                    shellInputText(text);
                }
            }
        });
    }

    private boolean pasteFallback(String text) {
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm == null) return false;
            cm.setPrimaryClip(android.content.ClipData.newPlainText("zankkb", text));
            android.view.accessibility.AccessibilityNodeInfo node = findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT);
            if (node == null) return false;
            android.view.accessibility.AccessibilityNodeInfo target = node;
            if (node.getChildCount() > 0) {
                android.view.accessibility.AccessibilityNodeInfo child = node.getChild(0);
                if (child != null) target = child;
            }
            boolean ok = target.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_PASTE);
            Log.i(TAG, "paste fallback ok=" + ok);
            try { if (target != node) target.recycle(); node.recycle(); } catch (Throwable ignored) {}
            return ok;
        } catch (Throwable t) {
            Log.w(TAG, "paste fallback failed: " + t.getMessage());
            return false;
        }
    }

    private void shellInputText(final String text) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    // Fallback for shells that support it (ASCII-safe). Spaces as %s.
                    String safe = text.replace(" ", "%s").replace("'", "").replace("\"", "");
                    Process p = Runtime.getRuntime().exec(new String[]{"sh", "-c", "input text '" + safe + "'"});
                    p.waitFor();
                } catch (Throwable t) {
                    Log.w(TAG, "shell input text failed: " + t.getMessage());
                }
            }
        }).start();
    }

    private void sendKey(final int code) {
        main.post(new Runnable() {
            public void run() {
                try {
                    if (code == KeyEvent.KEYCODE_BACK) { performGlobalAction(GLOBAL_ACTION_BACK); return; }
                    if (code == KeyEvent.KEYCODE_HOME) { performGlobalAction(GLOBAL_ACTION_HOME); return; }
                } catch (Throwable ignored) {}
                try {
                    android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
                    if (am != null) {
                        if (code == KeyEvent.KEYCODE_VOLUME_UP) { am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_RAISE, android.media.AudioManager.FLAG_SHOW_UI); return; }
                        if (code == KeyEvent.KEYCODE_VOLUME_DOWN) { am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI); return; }
                        if (code == KeyEvent.KEYCODE_VOLUME_MUTE) { am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_TOGGLE_MUTE, android.media.AudioManager.FLAG_SHOW_UI); return; }
                    }
                } catch (Throwable ignored) {}

                // Ask our IME to inject the key (works when a text field is focused)
                sendKeyToIme(code);

                // DPAD navigation via accessibility (Zank-style)
                try {
                    int dir = -1;
                    if (code == KeyEvent.KEYCODE_DPAD_UP) dir = android.view.View.FOCUS_UP;
                    else if (code == KeyEvent.KEYCODE_DPAD_DOWN) dir = android.view.View.FOCUS_DOWN;
                    else if (code == KeyEvent.KEYCODE_DPAD_LEFT) dir = android.view.View.FOCUS_LEFT;
                    else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) dir = android.view.View.FOCUS_RIGHT;
                    if (dir != -1) {
                        android.view.accessibility.AccessibilityNodeInfo focused = findFocusedNode();
                        if (focused == null) focused = findFocusableAny();
                        if (focused != null) {
                            android.view.accessibility.AccessibilityNodeInfo next = focused.focusSearch(dir);
                            if (next != null) {
                                next.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_FOCUS);
                                next.recycle();
                            }
                            focused.recycle();
                        }
                        shellKeyEvent(code);
                        return;
                    }
                } catch (Throwable t) { Log.w(TAG, "dpad err: " + t.getMessage()); }

                // OK/Enter: click focused node + IME enter
                try {
                    if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                        android.view.accessibility.AccessibilityNodeInfo focused = findFocusedNode();
                        if (focused != null) {
                            focused.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK);
                            focused.recycle();
                        }
                        shellKeyEvent(code);
                        return;
                    }
                } catch (Throwable ignored) {}

                // Delete: IME handles it via broadcast; also try shell
                if (code == KeyEvent.KEYCODE_DEL) {
                    shellKeyEvent(code);
                    return;
                }

                shellKeyEvent(code);
            }
        });
    }

    private void sendKeyToIme(int code) {
        try {
            android.content.Intent i = new android.content.Intent("com.subq.zankkb.KEY");
            i.setPackage(getPackageName());
            i.putExtra("code", code);
            sendBroadcast(i);
        } catch (Throwable ignored) {}
    }

    private android.view.accessibility.AccessibilityNodeInfo findFocusedNode() {
        try {
            android.view.accessibility.AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return null;
            android.view.accessibility.AccessibilityNodeInfo focused = root.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT);
            if (focused == null) focused = root.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
            if (focused != null) { root.recycle(); return focused; }
            // traverse like Zank p()
            java.util.ArrayList<android.view.accessibility.AccessibilityNodeInfo> q = new java.util.ArrayList<android.view.accessibility.AccessibilityNodeInfo>();
            q.add(root);
            while (!q.isEmpty()) {
                android.view.accessibility.AccessibilityNodeInfo n = q.remove(0);
                int cc = n.getChildCount();
                for (int k = 0; k < cc; k++) {
                    try {
                        android.view.accessibility.AccessibilityNodeInfo c = n.getChild(k);
                        if (c == null) continue;
                        if (c.isFocused()) { root.recycle(); return c; }
                        q.add(c);
                    } catch (Throwable ignored) {}
                }
            }
            try { root.recycle(); } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
        return null;
    }

    private android.view.accessibility.AccessibilityNodeInfo findFocusableAny() {
        try {
            android.view.accessibility.AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return null;
            java.util.ArrayList<android.view.accessibility.AccessibilityNodeInfo> q = new java.util.ArrayList<android.view.accessibility.AccessibilityNodeInfo>();
            q.add(root);
            while (!q.isEmpty()) {
                android.view.accessibility.AccessibilityNodeInfo n = q.remove(0);
                int cc = n.getChildCount();
                for (int k = 0; k < cc; k++) {
                    try {
                        android.view.accessibility.AccessibilityNodeInfo c = n.getChild(k);
                        if (c == null) continue;
                        if (c.isFocusable() && c.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_FOCUS)) {
                            root.recycle();
                            return c;
                        }
                        q.add(c);
                    } catch (Throwable ignored) {}
                }
            }
            try { root.recycle(); } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
        return null;
    }

    private void shellKeyEvent(final int code) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    Process p = Runtime.getRuntime().exec(new String[]{"sh", "-c", "input keyevent " + code});
                    int rc = p.waitFor();
                    Log.i(TAG, "keyevent " + code + " rc=" + rc);
                } catch (Throwable t) {
                    Log.w(TAG, "shell keyevent failed: " + t.getMessage());
                }
            }
        }).start();
    }

    private void startZankTcpAccept(final ServerSocket server) {
        Thread t = new Thread(new Runnable() {
            public void run() {
                while (!server.isClosed()) {
                    try {
                        final Socket socket = server.accept();
                        Thread w = new Thread(new Runnable() {
                            public void run() {
                                try {
                                    InputStream in = socket.getInputStream();
                                    String data = B(in);
                                    handleZankCommand(data);
                                } catch (Throwable ignored) {}
                                finally { closeQuietly(socket); }
                            }
                        });
                        w.setDaemon(true);
                        w.start();
                    } catch (IOException e) { break; }
                }
            }
        }, "zank-tcp-accept");
        t.setDaemon(true); t.start();
    }

    private void startZankUdp(final java.net.DatagramSocket socket) {
        Thread t = new Thread(new Runnable() {
            public void run() {
                byte[] buf = new byte[65535];
                while (!socket.isClosed()) {
                    try {
                        java.net.DatagramPacket p = new java.net.DatagramPacket(buf, buf.length);
                        socket.receive(p);
                        String data = new String(p.getData(), p.getOffset(), p.getLength(), UTF8);
                        handleZankCommand(data);
                        // simple discovery response
                        if (data.contains("zank")) {
                            byte[] resp = "zank-ok".getBytes(UTF8);
                            try { socket.send(new java.net.DatagramPacket(resp, resp.length, p.getAddress(), p.getPort())); } catch (Throwable ignored) {}
                        }
                    } catch (IOException e) { break; }
                }
            }
        }, "zank-udp");
        t.setDaemon(true); t.start();
    }

    private static String B(InputStream inputStream) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try {
            byte[] bArr = new byte[1024];
            int r4;
            do {
                r4 = inputStream.read(bArr, 0, 1024);
                if (r4 == -1) break;
                out.write(bArr, 0, r4);
            } while (r4 >= 1024);
            out.flush();
        } catch (Exception ignored) {}
        return new String(out.toByteArray(), UTF8);
    }

    private void handleZankCommand(String data) {
        if (data == null) return;
        String s = data.trim();
        if (s.isEmpty()) return;
        Log.i(TAG, "cmd: " + (s.length() > 80 ? s.substring(0,80) : s));
        try {
            if (s.startsWith("setText")) {
                int idx = s.indexOf("xt");
                String text = idx >= 0 && s.length() > idx + 3 ? s.substring(idx + 3) : "";
                commit(text);
                return;
            }
            if (s.startsWith("pressEnter")) {
                String text = s.length() > 11 ? s.substring(11) : "";
                if (!text.isEmpty()) commit(text.replace("%s", " "));
                sendKey(KeyEvent.KEYCODE_ENTER);
                return;
            }
            if (s.startsWith("keyevent")) {
                // keyevent 66 / keyevent KEYCODE_...
                String[] parts = s.split("\\s+");
                if (parts.length > 1) {
                    try { sendKey(Integer.parseInt(parts[1].trim())); return; } catch (Exception ignored) {}
                }
            }
            if (s.startsWith("mouseClick") || s.equals("click")) { clickCursor(); return; }
            if (s.startsWith("mouse ")) {
                String[] p = s.split("\\s+");
                if (p.length >= 3) {
                    try { moveCursor((int)Float.parseFloat(p[1]), (int)Float.parseFloat(p[2])); } catch (Exception ignored) {}
                }
                return;
            }
            // common dpad/keys
            if (s.equals("dpadUp")) { sendKey(KeyEvent.KEYCODE_DPAD_UP); return; }
            if (s.equals("dpadDown")) { sendKey(KeyEvent.KEYCODE_DPAD_DOWN); return; }
            if (s.equals("dpadLeft")) { sendKey(KeyEvent.KEYCODE_DPAD_LEFT); return; }
            if (s.equals("dpadRight")) { sendKey(KeyEvent.KEYCODE_DPAD_RIGHT); return; }
            if (s.equals("dpadCenter")) { sendKey(KeyEvent.KEYCODE_DPAD_CENTER); return; }
            if (s.equals("back")) { sendKey(KeyEvent.KEYCODE_BACK); return; }
            if (s.equals("home")) { sendKey(KeyEvent.KEYCODE_HOME); return; }
            if (s.equals("pressMenu") || s.equals("menu")) { sendKey(KeyEvent.KEYCODE_MENU); return; }
            if (s.equals("volumeUp")) { sendKey(KeyEvent.KEYCODE_VOLUME_UP); return; }
            if (s.equals("volumeDown")) { sendKey(KeyEvent.KEYCODE_VOLUME_DOWN); return; }
            if (s.equals("volumeMute")) { sendKey(KeyEvent.KEYCODE_VOLUME_MUTE); return; }
            // fallback: treat as text
            // commit(s);
        } catch (Throwable t) { Log.w(TAG, "cmd err: " + t.getMessage()); }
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