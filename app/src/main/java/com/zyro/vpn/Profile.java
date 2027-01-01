package com.zyro.vpn;

import org.json.JSONException;
import org.json.JSONObject;

/** One server configuration. */
public class Profile {
    public String id = java.util.UUID.randomUUID().toString();
    public String name = "";
    public String protocol = "vless";   // vless, vmess, trojan, shadowsocks, custom
    public String address = "";
    public int port = 443;
    public String secret = "";          // UUID or password
    public String method = "";          // VMess security or Shadowsocks cipher
    public String flow = "";
    public String network = "ws";       // tcp, ws, grpc, httpupgrade, xhttp
    public String security = "tls";     // none, tls, reality
    public String host = "";
    public String path = "";            // gRPC: serviceName
    public String headerType = "";
    public String mode = "";
    public String sni = "";
    public String alpn = "";
    public String fingerprint = "";
    public String publicKey = "";
    public String shortId = "";
    public String spiderX = "";
    public String pinSha256 = "";
    public String raw = "";             // full Xray JSON for custom profiles
    public boolean locked;              // imported from a locked link: no viewing, editing or sharing

    private static final String[] KEYS = {"id", "name", "protocol", "address", "secret", "method", "flow",
            "network", "security", "host", "path", "headerType", "mode", "sni", "alpn", "fingerprint",
            "publicKey", "shortId", "spiderX", "pinSha256", "raw"};

    private String[] values() {
        return new String[]{id, name, protocol, address, secret, method, flow, network, security, host, path,
                headerType, mode, sni, alpn, fingerprint, publicKey, shortId, spiderX, pinSha256, raw};
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        String[] v = values();
        for (int i = 0; i < KEYS.length; i++) o.put(KEYS[i], v[i]);
        o.put("port", port);
        if (locked) o.put("locked", true);
        return o;
    }

    public static Profile fromJson(JSONObject o) {
        Profile p = new Profile();
        p.id = o.optString("id", p.id);
        p.name = o.optString("name");
        p.protocol = o.optString("protocol", "vless");
        p.address = o.optString("address");
        p.port = o.optInt("port", 443);
        p.secret = o.optString("secret");
        p.method = o.optString("method");
        p.flow = o.optString("flow");
        p.network = o.optString("network", "tcp");
        p.security = o.optString("security", "none");
        p.host = o.optString("host");
        p.path = o.optString("path");
        p.headerType = o.optString("headerType");
        p.mode = o.optString("mode");
        p.sni = o.optString("sni");
        p.alpn = o.optString("alpn");
        p.fingerprint = o.optString("fingerprint");
        p.publicKey = o.optString("publicKey");
        p.shortId = o.optString("shortId");
        p.spiderX = o.optString("spiderX");
        p.pinSha256 = o.optString("pinSha256");
        p.raw = o.optString("raw");
        p.locked = o.optBoolean("locked", false);
        return p;
    }

    public String summary() {
        if ("custom".equals(protocol)) return "CUSTOM JSON";
        String s = protocol.toUpperCase() + " · " + network.toUpperCase();
        if (!"none".equals(security)) s += " · " + security.toUpperCase();
        return s;
    }
}
