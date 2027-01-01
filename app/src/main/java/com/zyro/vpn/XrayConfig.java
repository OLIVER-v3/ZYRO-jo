package com.zyro.vpn;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Builds the Xray JSON for a profile. */
public final class XrayConfig {
    private XrayConfig() {}

    static final int MTU = 1500;

    static final String PROBE_URL = "https://www.gstatic.com/generate_204";

    /**
     * Smart Connect: every server is an outbound. Xray tests them each minute and new
     * connections use the one with the lowest delay, without restarting the VPN.
     * The first profile is used until the first test has finished.
     */
    public static String forSmart(java.util.List<Profile> group, String probeUrl) throws JSONException {
        JSONObject root = new JSONObject(forVpn(group.get(0)));
        JSONArray outbounds = new JSONArray();
        for (int i = 0; i < group.size(); i++) outbounds.put(proxy(group.get(i)).put("tag", "proxy-" + i));
        outbounds.put(new JSONObject().put("tag", "direct").put("protocol", "freedom"));
        root.put("outbounds", outbounds);

        root.put("observatory", new JSONObject()
                .put("subjectSelector", new JSONArray().put("proxy-"))
                .put("probeUrl", probeUrl)
                .put("probeInterval", "1m")
                .put("enableConcurrency", true));

        JSONObject routing = root.getJSONObject("routing");
        routing.put("balancers", new JSONArray().put(new JSONObject()
                .put("tag", "auto")
                .put("selector", new JSONArray().put("proxy-"))
                .put("strategy", new JSONObject().put("type", "leastPing"))
                .put("fallbackTag", "proxy-0")));
        routing.getJSONArray("rules").put(new JSONObject()
                .put("type", "field").put("network", "tcp,udp").put("balancerTag", "auto"));

        // Per-server counters tell the screen which server is carrying the traffic.
        root.put("stats", new JSONObject());
        root.put("policy", new JSONObject().put("system", new JSONObject()
                .put("statsOutboundUplink", true).put("statsOutboundDownlink", true)));
        return root.toString();
    }

    /** Full config with the TUN inbound, used by the VPN service. */
    public static String forVpn(Profile p) throws JSONException {
        JSONObject root = base(p);
        JSONObject tun = new JSONObject()
                .put("tag", "tun")
                .put("protocol", "tun")
                .put("settings", new JSONObject().put("name", "xray0").put("MTU", MTU))
                .put("sniffing", new JSONObject()
                        .put("enabled", true)
                        .put("destOverride", new JSONArray().put("http").put("tls").put("quic"))
                        .put("routeOnly", true));
        root.put("inbounds", new JSONArray().put(tun));
        return root.toString();
    }

    /** Config without inbounds, used for the delay test. */
    public static String forPing(Profile p) throws JSONException {
        JSONObject root = base(p);
        root.remove("inbounds");
        return root.toString();
    }

    private static JSONObject base(Profile p) throws JSONException {
        if ("custom".equals(p.protocol)) return new JSONObject(p.raw);

        JSONObject root = new JSONObject();
        root.put("log", new JSONObject().put("loglevel", "warning"));

        // Resolve domains inside Xray so DNS requests follow the VPN proxy path.
        // Keep two independent public resolvers as fallback.
        root.put("dns", new JSONObject()
                .put("servers", new JSONArray()
                        .put("1.1.1.1")
                        .put("9.9.9.9"))
                .put("queryStrategy", "UseIP")
                .put("disableCache", false));

        root.put("outbounds", new JSONArray()
                .put(proxy(p))
                .put(new JSONObject().put("tag", "direct").put("protocol", "freedom")));

        JSONArray lan = new JSONArray();
        for (String cidr : new String[]{"10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "127.0.0.0/8", "fc00::/7"}) {
            lan.put(cidr);
        }
        root.put("routing", new JSONObject()
                .put("domainStrategy", "AsIs")
                .put("rules", new JSONArray().put(new JSONObject()
                        .put("type", "field").put("ip", lan).put("outboundTag", "direct"))));
        return root;
    }

    private static JSONObject proxy(Profile p) throws JSONException {
        // Flat settings: Xray 26 removed the old "vnext" and "servers" lists.
        JSONObject settings = new JSONObject().put("address", p.address).put("port", p.port);
        if ("vless".equals(p.protocol)) {
            settings.put("id", p.secret).put("encryption", p.method.isEmpty() ? "none" : p.method);
            if (!p.flow.isEmpty()) settings.put("flow", p.flow);
        } else if ("vmess".equals(p.protocol)) {
            settings.put("id", p.secret).put("security", p.method.isEmpty() ? "auto" : p.method);
        } else {
            settings.put("password", p.secret);
            if ("shadowsocks".equals(p.protocol)) settings.put("method", p.method);
        }
        return new JSONObject()
                .put("tag", "proxy")
                .put("protocol", p.protocol)
                .put("settings", settings)
                .put("streamSettings", stream(p));
    }

    private static JSONObject stream(Profile p) throws JSONException {
        JSONObject s = new JSONObject().put("network", p.network).put("security", p.security);
        JSONObject t = new JSONObject();
        switch (p.network) {
            case "ws":
            case "httpupgrade":
            case "xhttp":
                t.put("path", p.path.isEmpty() ? "/" : p.path);
                if (!p.host.isEmpty()) t.put("host", p.host);
                if ("xhttp".equals(p.network) && !p.mode.isEmpty()) t.put("mode", p.mode);
                s.put(p.network + "Settings", t);
                break;
            case "grpc":
                t.put("serviceName", p.path);
                t.put("multiMode", "multi".equals(p.mode));
                if (!p.host.isEmpty()) t.put("authority", p.host);
                s.put("grpcSettings", t);
                break;
            default:
                if ("http".equals(p.headerType)) {
                    JSONObject request = new JSONObject()
                            .put("path", new JSONArray().put(p.path.isEmpty() ? "/" : p.path));
                    if (!p.host.isEmpty()) {
                        request.put("headers", new JSONObject().put("Host", new JSONArray().put(p.host)));
                    }
                    t.put("header", new JSONObject().put("type", "http").put("request", request));
                    s.put("tcpSettings", t);
                }
        }

        String serverName = !p.sni.isEmpty() ? p.sni : !p.host.isEmpty() ? p.host : p.address;
        if ("tls".equals(p.security)) {
            JSONObject tls = new JSONObject().put("serverName", serverName);
            if (!p.alpn.isEmpty()) {
                JSONArray alpn = new JSONArray();
                for (String a : p.alpn.split(",")) alpn.put(a.trim());
                tls.put("alpn", alpn);
            }
            if (!p.fingerprint.isEmpty()) tls.put("fingerprint", p.fingerprint);
            if (!p.pinSha256.isEmpty()) tls.put("pinnedPeerCertSha256", p.pinSha256);
            s.put("tlsSettings", tls);
        } else if ("reality".equals(p.security)) {
            s.put("realitySettings", new JSONObject()
                    .put("serverName", serverName)
                    .put("fingerprint", p.fingerprint.isEmpty() ? "chrome" : p.fingerprint)
                    .put("publicKey", p.publicKey)
                    .put("shortId", p.shortId)
                    .put("spiderX", p.spiderX));
        }
        return s;
    }
}
