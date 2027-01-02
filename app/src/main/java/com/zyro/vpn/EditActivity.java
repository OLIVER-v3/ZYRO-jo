package com.zyro.vpn;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.Arrays;
import java.util.List;

public class EditActivity extends Activity {
    private LinearLayout form;
    private Profile profile;
    private EditText name, address, port, secret, method, flow, host, path, sni, alpn, fp, pbk, sid, pin, raw;
    private Spinner protocol, network, security;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Store.localized(base));
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_edit);
        form = findViewById(R.id.form);
        // A panel that nearly fills the screen.
        android.util.DisplayMetrics screen = getResources().getDisplayMetrics();
        getWindow().setLayout((int) (screen.widthPixels * 0.94f), (int) (screen.heightPixels * 0.86f));

        String id = getIntent().getStringExtra("id");
        profile = new Profile();
        for (Profile p : Store.profiles(this)) if (p.id.equals(id)) profile = p;

        if (profile.locked) {
            finish();
            return;
        }
        name = field(getString(R.string.name), profile.name);
        if ("custom".equals(profile.protocol)) {
            raw = field("JSON", profile.raw);
            raw.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            raw.setMinLines(12);
        } else {
            protocol = choice("Protocol", profile.protocol, "vless", "vmess", "trojan", "shadowsocks");
            address = field(getString(R.string.address), profile.address);
            port = field("Port", String.valueOf(profile.port));
            port.setInputType(InputType.TYPE_CLASS_NUMBER);
            secret = field("UUID / Password", profile.secret);
            method = field("Method / Security (VMess, SS)", profile.method);
            flow = field("Flow", profile.flow);
            network = choice("Network", profile.network, "tcp", "ws", "grpc", "httpupgrade", "xhttp");
            security = choice("TLS", profile.security, "none", "tls", "reality");
            host = field("Host", profile.host);
            path = field("Path / serviceName", profile.path);
            sni = field("SNI", profile.sni);
            alpn = field("ALPN", profile.alpn);
            fp = field("Fingerprint", profile.fingerprint);
            pbk = field("Reality publicKey", profile.publicKey);
            sid = field("Reality shortId", profile.shortId);
            pin = field("pinnedPeerCertSha256", profile.pinSha256);
        }

        Button save = findViewById(R.id.save);
        save.setOnClickListener(v -> save());
        findViewById(R.id.cancel).setOnClickListener(v -> finish());
    }

    private void label(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(getColor(R.color.text));
        t.setTextSize(14);
        t.setPadding(0, dp(14), 0, dp(2));
        form.addView(t);
        String help = help(text);
        if (help != null) {
            TextView h = new TextView(this);
            h.setText(help);
            h.setTextColor(getColor(R.color.muted));
            h.setTextSize(12);
            h.setPadding(0, 0, 0, dp(4));
            form.addView(h);
        }
    }

    private EditText field(String title, String value) {
        label(title);
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setText(value);
        e.setTextColor(getColor(R.color.text));
        e.setTextSize(15);
        e.setBackgroundResource(R.drawable.bg_input);
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        form.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }

    private Spinner choice(String title, String value, String... options) {
        label(title);
        Spinner s = new Spinner(this);
        List<String> items = new java.util.ArrayList<>(Arrays.asList(options));
        if (!items.contains(value)) items.add(value);   // keep values this form does not list
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        s.setSelection(items.indexOf(value));
        s.setMinimumHeight(dp(44));
        s.setBackgroundResource(R.drawable.bg_input);
        form.addView(s, new LinearLayout.LayoutParams(-1, -2));
        return s;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** One line that explains a box; null when the title says enough. */
    private String help(String title) {
        boolean km = "km".equals(Store.language(this));
        switch (title) {
            case "UUID / Password": return km ? "លេខសម្ងាត់ពី server" : "Secret from your server";
            case "Port": return km ? "លេខ port ឧ. 443" : "For example 443";
            case "Method / Security (VMess, SS)": return km ? "ប្រភេទ encryption (ទុកទំនេរក៏បាន សម្រាប់ VLESS)" : "Encryption (can be empty for VLESS)";
            case "Flow": return km ? "ប្រើសម្រាប់ Reality/TLS លើ TCP ប៉ុណ្ណោះ" : "Only for Reality/TLS over TCP";
            case "Network": return km ? "វិធីបញ្ជូនទិន្នន័យ" : "Transport type";
            case "TLS": return km ? "ប្រភេទសុវត្ថិភាព" : "Security type";
            case "Host": return km ? "Domain ក្នុង header" : "Domain sent in the header";
            case "Path / serviceName": return km ? "ផ្លូវ ឧ. /ws" : "For example /ws";
            case "SNI": return km ? "Domain សម្រាប់ TLS" : "Domain used for TLS";
            case "ALPN": return km ? "ទុកទំនេរបាន ឧ. h2,http/1.1" : "Optional, e.g. h2,http/1.1";
            case "Fingerprint": return km ? "ធ្វើត្រាប់ browser ឧ. chrome" : "Browser imitation, e.g. chrome";
            case "Reality publicKey": return km ? "សម្រាប់ Reality ប៉ុណ្ណោះ" : "Reality only";
            case "Reality shortId": return km ? "សម្រាប់ Reality ប៉ុណ្ណោះ" : "Reality only";
            case "pinnedPeerCertSha256": return km ? "ទុកទំនេរ បើមិនដឹង" : "Leave empty if unsure";
            default: return null;
        }
    }

    private static String text(EditText e) {
        return e.getText().toString().trim();
    }

    private void save() {
        profile.name = text(name);
        boolean valid;
        if (raw != null) {
            profile.raw = text(raw);
            try {
                valid = new JSONObject(profile.raw).has("outbounds");
            } catch (Exception e) {
                valid = false;
            }
        } else {
            profile.protocol = (String) protocol.getSelectedItem();
            profile.address = text(address);
            try {
                profile.port = Integer.parseInt(text(port));
            } catch (NumberFormatException e) {
                profile.port = 0;
            }
            profile.secret = text(secret);
            profile.method = text(method);
            profile.flow = text(flow);
            profile.network = (String) network.getSelectedItem();
            profile.security = (String) security.getSelectedItem();
            profile.host = text(host);
            profile.path = text(path);
            profile.sni = text(sni);
            profile.alpn = text(alpn);
            profile.fingerprint = text(fp);
            profile.publicKey = text(pbk);
            profile.shortId = text(sid);
            profile.pinSha256 = text(pin);
            valid = !profile.address.isEmpty() && !profile.secret.isEmpty()
                    && profile.port > 0 && profile.port <= 65535;
        }
        if (!valid) {
            Toast.makeText(this, R.string.invalid, Toast.LENGTH_LONG).show();
            return;
        }
        if (profile.name.isEmpty()) profile.name = raw != null ? "Custom config" : profile.address;

        List<Profile> all = Store.profiles(this);
        boolean replaced = false;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id.equals(profile.id)) {
                all.set(i, profile);
                replaced = true;
            }
        }
        if (!replaced) all.add(profile);
        Store.save(this, all);
        if (profile.id.equals(ZyroVpnService.activeId)) {
            Toast.makeText(this, R.string.reconnect_hint, Toast.LENGTH_LONG).show();
        }
        finish();
    }
}
