package com.subq.zankkb;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

public class SettingsActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("Zank KB");
        title.setTextSize(26);
        root.addView(title);

        TextView info = new TextView(this);
        info.setTextSize(16);
        info.setPadding(0, pad / 2, 0, pad);
        info.setText("1) Bu klavyeyi etkinleştir ve seç.\n"
                + "2) Box ile iPhone aynı Wi-Fi ağında olsun.\n"
                + "3) iPhone'da Safari ile şu adresi aç:\n\n"
                + "http://" + localIp() + ":" + ZankImeService.HTTP_PORT + "/\n\n"
                + "Metni yaz, Gönder'e bas. Türkçe karakterler desteklenir.\n\n"
                + "Not: Bu klavye seçili ve bir metin alanı odaklı olduğu sürece çalışır.");
        root.addView(info);

        Button enable = new Button(this);
        enable.setText("Klavyeyi etkinleştir (ayarlar)");
        enable.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
            }
        });
        root.addView(enable);

        Button pick = new Button(this);
        pick.setText("Klavye seç");
        pick.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.showInputMethodPicker();
                }
            }
        });
        root.addView(pick);

        setContentView(scroll);
    }

    private String localIp() {
        try {
            for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp() || nif.isLoopback()) {
                    continue;
                }
                for (InetAddress addr : Collections.list(nif.getInetAddresses())) {
                    if (addr instanceof Inet4Address && addr.isSiteLocalAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "<box-ip>";
    }
}
