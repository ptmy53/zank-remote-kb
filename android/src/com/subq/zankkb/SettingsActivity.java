package com.subq.zankkb;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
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
        info.setText("1) Bu servisi etkinleştir: Ayarlar > Erişilebilirlik > Zank KB.\n"
                + "2) Box ile iPhone aynı Wi-Fi ağında olsun.\n"
                + "3) iPhone'da Safari ile şu adresi aç:\n\n"
                + "http://" + localIp() + ":" + 8765 + "/\n\n"
                + "Metin gönder, tuşlara bas, fare alanıyla imleci kontrol et.\n\n"
                + "Not: Metin yazma, odaklanmış giriş alanında ACTION_SET_TEXT destekleyen uygulamalarda çalışır.");
        root.addView(info);

        Button enable = new Button(this);
        enable.setText("Erişilebilirlik ayarlarını aç");
        enable.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                } catch (Exception ignored) {}
            }
        });
        root.addView(enable);

        setContentView(scroll);
    }

    private String localIp() {
        try {
            for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp() || nif.isLoopback()) continue;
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
