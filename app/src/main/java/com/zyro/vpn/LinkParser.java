package com.zyro.vpn;

import android.util.Base64;

import org.json.JSONObject;

import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reads vless://, vmess://, trojan://, ss:// links, subscription text and raw Xray JSON. */
public final class LinkParser {
    private LinkParser() {}

    public static List<Profile> parseAll(String text) {
        List<Profile> out = new ArrayList<>();
        if (text == null) return out;
        text = text.trim();
        if (text.startsWith("{")) {
            try {
                JSONObject o = new JSONObject(text);
                if (o.has("outbounds")) {
                    Profile p = new Profile();
                    p.protocol = "custom";
                    p.name = o.optString("remarks", "Custom config");
                    p.raw = text;
                    out.add(p);
                }
            } catch (Exception ignored) {
            }
            return out;
        }
        if (!text.contains("://")) {
            String decoded = decodeBase64(text);   // base64 subscription body
            if (decoded != null) text = decoded;
        }
        for (String line : text.split("\\s*[\\r\\n]+\\s*")) {
            Profile p = parse(line.trim());
            if (p != null) out.add(p);
        }
        return out;
    }

    public static Profile parse(String link) {
        try {
            Profile p;
            if (link.startsWith("vmess://")) p = vmess(link.substring(8));
            else if (link.startsWith("vless://")) p = standard("vless", link.substring(8));
            else if (link.startsWith("trojan://")) p = standard("trojan", link.substring(9));
            else if (link.startsWith("ss://")) p = shadowsocks(link.substring(5));
            else if (link.startsWith("zyro://")) p = ZyroLink.decode(link);
            else return null;
            if (p != null && "custom".equals(p.protocol)) {
                return new JSONObject(p.raw).has("outbounds") ? p : null;
            }
            if (p == null || p.address.isEmpty() || p.secret.isEmpty() || p.port < 1 || p.port > 65535) return null;
            if (p.name.isEmpty()) p.name = p.address + ":" + p.port;
            return p;
        } catch (Exception e) {
            return null;
        }
    }

    private static Profile standard(String protocol, String body) throws Exception {
        Profile p = new Profile();
        p.protocol = protocol;
        int hash = body.indexOf('#');
        if (hash >= 0) {
            p.name = decode(body.substring(hash + 1));
            body = body.substring(0, hash);
        }
        Map<String, String> q = new HashMap<>();
        int question = body.indexOf('?');
        if (question >= 0) {
            for (String pair : body.substring(question + 1).split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0) q.put(pair.substring(0, eq), decode(pair.substring(eq + 1)));
            }
            body = body.substring(0, question);
        }
        int at = body.lastIndexOf('@');
        if (at < 0) return null;
        p.secret = decode(body.substring(0, at));
        hostPort(p, body.substring(at + 1));

        p.network = network(get(q, "type", "tcp"));
        p.security = get(q, "security", "trojan".equals(protocol) ? "tls" : "none");
        p.host = get(q, "host", "");
        p.path = get(q, "grpc".equals(p.network) ? "serviceName" : "path", "");
        p.headerType = get(q, "headerType", "");
        p.mode = get(q, "mode", "");
        p.flow = get(q, "flow", "");
        if ("vless".equals(protocol)) p.method = get(q, "encryption", "none");
        p.sni = get(q, "sni", get(q, "peer", ""));
        p.alpn = get(q, "alpn", "");
        p.fingerprint = get(q, "fp", "");
        p.publicKey = get(q, "pbk", "");
        p.shortId = get(q, "sid", "");
        p.spiderX = get(q, "spx", "");
        p.pinSha256 = get(q, "pcs", "");
        return p;
    }

    private static Profile vmess(String body) throws Exception {
        String json = decodeBase64(body);
        if (json == null) return null;
        JSONObject o = new JSONObject(json);
        Profile p = new Profile();
        p.protocol = "vmess";
        p.name = o.optString("ps");
        p.address = o.optString("add");
        p.port = Integer.parseInt(o.optString("port", "443").trim());
        p.secret = o.optString("id");
        p.method = o.optString("scy", "auto");
        p.network = network(o.optString("net", "tcp"));
        p.security = "tls".equals(o.optString("tls")) ? "tls" : "none";
        p.host = o.optString("host");
        p.path = o.optString("path");
        p.headerType = o.optString("type");
        p.sni = o.optString("sni");
        p.alpn = o.optString("alpn");
        p.fingerprint = o.optString("fp");
        return p;
    }

    private static Profile shadowsocks(String body) throws Exception {
        Profile p = new Profile();
        p.protocol = "shadowsocks";
        p.network = "tcp";
        p.security = "none";
        int hash = body.indexOf('#');
        if (hash >= 0) {
            p.name = decode(body.substring(hash + 1));
            body = body.substring(0, hash);
        }
        int question = body.indexOf('?');
        if (question >= 0) {
            if (body.substring(question).contains("plugin=")) return null;   // plugins not supported
            body = body.substring(0, question);
        }
        if (body.endsWith("/")) body = body.substring(0, body.length() - 1);
        if (body.indexOf('@') < 0) body = decodeBase64(body);
        if (body == null) return null;
        int at = body.lastIndexOf('@');
        String user = decode(body.substring(0, at));
        if (user.indexOf(':') < 0) user = decodeBase64(user);
        if (user == null) return null;
        int colon = user.indexOf(':');
        p.method = user.substring(0, colon);
        p.secret = user.substring(colon + 1);
        hostPort(p, body.substring(at + 1));
        return p;
    }

    private static void hostPort(Profile p, String s) {
        if (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        int colon = s.lastIndexOf(':');
        p.address = s.substring(0, colon).replace("[", "").replace("]", "");
        p.port = Integer.parseInt(s.substring(colon + 1));
    }

    private static String network(String n) {
        if (n.isEmpty() || "raw".equals(n)) return "tcp";
        if ("splithttp".equals(n)) return "xhttp";
        return n;
    }

    private static String get(Map<String, String> q, String key, String fallback) {
        String v = q.get(key);
        return v == null || v.isEmpty() ? fallback : v;
    }

    /** Percent decoding that leaves '+' unchanged. */
    private static String decode(String s) {
        try {
            return URLDecoder.decode(s.replace("+", "%2B"), "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    static String decodeBase64(String s) {
        try {
            s = s.replaceAll("\\s", "").replace('-', '+').replace('_', '/');
            while (s.length() % 4 != 0) s += "=";
            return new String(Base64.decode(s, Base64.DEFAULT), "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }
}
