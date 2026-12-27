package com.nodespeed.app;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 节点链接解析：hy2 / ss / vless / trojan / vmess。纯 Java，可桌面自测。 */
public class NodeParser {

    public static class Node {
        public String name = "";
        public String type = "";        // hysteria2/shadowsocks/vless/trojan/vmess
        public String server = "";
        public int port = 0;
        public String password = "";    // hy2/ss/trojan
        public String cipher = "";      // ss/vmess
        public String uuid = "";        // vless/vmess
        public Map<String, String> params = new LinkedHashMap<>();
        public String raw = ""; // 原始链接（仅本地）
    }

    public static List<Node> parseAll(String text) {
        List<Node> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("[\\r\\n]+")) {
            String s = line.trim();
            if (s.isEmpty()) continue;
            try {
                Node n = parseOne(s);
                if (n != null) { n.raw = s; out.add(n); }
            } catch (Exception ignored) { }
        }
        // 重名加序号
        Map<String, Integer> seen = new LinkedHashMap<>();
        for (Node n : out) {
            if (n.name == null || n.name.isEmpty()) n.name = n.type + "-" + n.server;
            int c = seen.containsKey(n.name) ? seen.get(n.name) + 1 : 1;
            seen.put(n.name, c);
            if (c > 1) n.name = n.name + " " + c;
        }
        return out;
    }

    public static Node parseOne(String s) throws Exception {
        String lower = s.toLowerCase();
        if (lower.startsWith("hysteria2://") || lower.startsWith("hy2://")) return parseUri(s, "hysteria2");
        if (lower.startsWith("trojan://")) return parseUri(s, "trojan");
        if (lower.startsWith("vless://")) return parseUri(s, "vless");
        if (lower.startsWith("ss://")) return parseSs(s);
        if (lower.startsWith("vmess://")) return parseVmess(s);
        return null;
    }

    private static String[] splitFragment(String s) {
        int i = s.indexOf('#');
        if (i < 0) return new String[]{s, ""};
        return new String[]{s.substring(0, i), urlDecode(s.substring(i + 1))};
    }

    private static Node parseUri(String s, String type) throws Exception {
        String[] f = splitFragment(s);
        String body = f[0].substring(f[0].indexOf("://") + 3);
        String query = "";
        int q = body.indexOf('?');
        if (q >= 0) { query = body.substring(q + 1); body = body.substring(0, q); }
        if (body.endsWith("/")) body = body.substring(0, body.length() - 1);
        int at = body.lastIndexOf('@');
        if (at < 0) return null;
        String auth = urlDecode(body.substring(0, at));
        String hostPort = body.substring(at + 1);
        Node n = new Node();
        n.type = type;
        n.name = f[1];
        n.params = parseQuery(query);
        parseHostPort(n, hostPort);
        if ("vless".equals(type)) n.uuid = auth; else n.password = auth;
        return n;
    }

    private static Node parseSs(String s) throws Exception {
        String[] f = splitFragment(s);
        String body = f[0].substring(5);
        String query = "";
        int q = body.indexOf('?');
        if (q >= 0) { query = body.substring(q + 1); body = body.substring(0, q); }
        if (body.endsWith("/")) body = body.substring(0, body.length() - 1);
        Node n = new Node();
        n.type = "shadowsocks";
        n.name = f[1];
        n.params = parseQuery(query);
        if (body.contains("@")) {
            int at = body.lastIndexOf('@');
            String userinfo = body.substring(0, at);
            String hostPort = body.substring(at + 1);
            String decoded = tryBase64(userinfo);
            String cred = (decoded != null && decoded.contains(":")) ? decoded : urlDecode(userinfo);
            int c = cred.indexOf(':');
            if (c < 0) return null;
            n.cipher = cred.substring(0, c);
            n.password = cred.substring(c + 1);
            parseHostPort(n, hostPort);
        } else {
            String decoded = tryBase64(body);
            if (decoded == null) return null;
            int at = decoded.lastIndexOf('@');
            if (at < 0) return null;
            String cred = decoded.substring(0, at);
            int c = cred.indexOf(':');
            if (c < 0) return null;
            n.cipher = cred.substring(0, c);
            n.password = cred.substring(c + 1);
            parseHostPort(n, decoded.substring(at + 1));
        }
        return n;
    }

    private static Node parseVmess(String s) throws Exception {
        String body = s.substring(8).trim();
        String json = tryBase64(body);
        if (json == null) return null;
        Node n = new Node();
        n.type = "vmess";
        n.name = jsonStr(json, "ps");
        n.server = jsonStr(json, "add");
        n.port = parseInt(jsonStr(json, "port"), 0);
        n.uuid = jsonStr(json, "id");
        n.cipher = jsonStr(json, "scy");
        if (n.cipher.isEmpty()) n.cipher = "auto";
        n.params.put("aid", jsonStr(json, "aid"));
        n.params.put("net", jsonStr(json, "net"));
        n.params.put("host", jsonStr(json, "host"));
        n.params.put("path", jsonStr(json, "path"));
        n.params.put("tls", jsonStr(json, "tls"));
        n.params.put("sni", jsonStr(json, "sni"));
        n.params.put("type", jsonStr(json, "type"));
        n.params.put("alpn", jsonStr(json, "alpn"));
        n.params.put("fp", jsonStr(json, "fp"));
        return n;
    }

    private static void parseHostPort(Node n, String hp) {
        hp = hp.trim();
        if (hp.startsWith("[")) { // IPv6
            int end = hp.indexOf(']');
            n.server = hp.substring(1, end);
            String rest = hp.substring(end + 1);
            n.port = rest.startsWith(":") ? parseInt(rest.substring(1), 0) : 0;
        } else {
            int c = hp.lastIndexOf(':');
            if (c >= 0) {
                n.server = hp.substring(0, c);
                n.port = parseInt(hp.substring(c + 1), 0);
            } else {
                n.server = hp;
            }
        }
        n.server = urlDecode(n.server);
    }

    public static Map<String, String> parseQuery(String q) {
        Map<String, String> m = new LinkedHashMap<>();
        if (q == null || q.isEmpty()) return m;
        for (String pair : q.split("&")) {
            int eq = pair.indexOf('=');
            if (eq >= 0) m.put(urlDecode(pair.substring(0, eq)), urlDecode(pair.substring(eq + 1)));
            else if (!pair.isEmpty()) m.put(urlDecode(pair), "");
        }
        return m;
    }

    public static String urlDecode(String s) {
        try { return URLDecoder.decode(s, "UTF-8"); }
        catch (UnsupportedEncodingException e) { return s; }
        catch (Exception e) { return s; }
    }

    public static String tryBase64(String s) {
        try {
            String t = s.trim().replace('-', '+').replace('_', '/');
            while (t.length() % 4 != 0) t += "=";
            return new String(Base64.getDecoder().decode(t), "UTF-8");
        } catch (Exception e) { return null; }
    }

    static int parseInt(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    /** 极简 JSON 字符串字段提取（vmess 用，避免依赖 org.json）。 */
    static String jsonStr(String json, String key) {
        String pat = "\"" + key + "\"";
        int i = json.indexOf(pat);
        if (i < 0) return "";
        int colon = json.indexOf(':', i + pat.length());
        if (colon < 0) return "";
        int j = colon + 1;
        while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
        if (j >= json.length()) return "";
        if (json.charAt(j) == '"') {
            StringBuilder sb = new StringBuilder();
            for (int k = j + 1; k < json.length(); k++) {
                char ch = json.charAt(k);
                if (ch == '\\' && k + 1 < json.length()) {
                    char nx = json.charAt(++k);
                    if (nx == 'n') sb.append('\n');
                    else if (nx == 't') sb.append('\t');
                    else if (nx == 'u' && k + 4 < json.length()) {
                        sb.append((char) Integer.parseInt(json.substring(k + 1, k + 5), 16));
                        k += 4;
                    } else sb.append(nx);
                } else if (ch == '"') break;
                else sb.append(ch);
            }
            return sb.toString();
        }
        int k = j;
        while (k < json.length() && ",}] \t\r\n".indexOf(json.charAt(k)) < 0) k++;
        return json.substring(j, k);
    }
}
