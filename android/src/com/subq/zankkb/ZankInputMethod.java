package com.subq.zankkb;

import android.inputmethodservice.InputMethodService;
import android.view.View;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class ZankInputMethod extends InputMethodService {
    static volatile ZankInputMethod instance;
    static volatile String pendingText = null;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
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
        super.onDestroy();
    }
}
