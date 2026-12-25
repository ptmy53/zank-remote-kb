package com.subq.zankkb;

import android.inputmethodservice.InputMethodService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class ZankInputMethod extends InputMethodService {
    static volatile ZankInputMethod instance;
    static volatile String pendingText = null;
    private BroadcastReceiver keyReceiver;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        keyReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                try {
                    int code = intent.getIntExtra("code", -1);
                    if (code < 0) return;
                    handleRemoteKey(code);
                } catch (Throwable ignored) {}
            }
        };
        IntentFilter f = new IntentFilter("com.subq.zankkb.KEY");
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(keyReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(keyReceiver, f);
    }

    void handleRemoteKey(int code) {
        try {
            if (code == KeyEvent.KEYCODE_DEL) {
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) { ic.deleteSurroundingText(1, 0); return; }
            }
            if (code == KeyEvent.KEYCODE_ENTER) {
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) {
                    ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
                    ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
                    return;
                }
            }
            // For dpad/other keys, try sending via input connection
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) {
                ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
                ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public View onCreateInputView() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad,pad,pad,pad);
        TextView tv = new TextView(this);
        tv.setText("Zank KB aktif. Telefonda yazıp Gönder'e bas.");
        layout.addView(tv);
        Button b = new Button(this);
        b.setText("Bekleyen metni yapıştır");
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { flushPending(); }
        });
        layout.addView(b);
        return layout;
    }

    @Override
    public void onStartInputView(android.view.inputmethod.EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        flushPending();
    }

    void flushPending() {
        String t = pendingText;
        if (t == null) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.commitText(t, 1);
            pendingText = null;
        }
    }

    static boolean commitFromRemote(String text) {
        pendingText = text;
        ZankInputMethod inst = instance;
        if (inst != null) {
            final ZankInputMethod i = inst;
            try {
                android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
                h.post(new Runnable() { public void run() { i.flushPending(); } });
            } catch (Throwable ignored) {}
            return true;
        }
        return false;
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        try { if (keyReceiver != null) unregisterReceiver(keyReceiver); } catch (Throwable ignored) {}
        super.onDestroy();
    }
}
