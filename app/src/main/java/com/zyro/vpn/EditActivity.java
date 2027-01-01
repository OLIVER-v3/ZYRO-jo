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
    }

    private void label(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(getColor(R.color.muted));
        t.setPadding(0, 24, 0, 0);
        form.addView(t);
    }

    private EditText field(String title, String value) {
        label(title);
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setText(value);
        e.setTextColor(getColor(R.color.text));
        form.addView(e);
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
        s.setMinimumHeight(120);
        form.addView(s, new LinearLayout.LayoutParams(-1, -2));
        return s;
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
