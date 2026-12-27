package com.nodespeed.app;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Clash YAML proxies 解析（块式 + 流式）与订阅 base64 解码。纯 Java，可桌面自测。 */
public class YamlNodes {

    public static List<NodeParser.Node> parseAll(String text) {
        List<NodeParser.Node> out = new ArrayList<>();
        if (text == null) return out;
        String t = text.trim();
        // 整段 base64 订阅
        if (!t.contains("://") && !t.contains("proxies") && t.length() > 40) {
            String dec = NodeParser.tryBase64(t.replaceAll("\\s", ""));
            if (dec != null && dec.contains("://")) return NodeParser.parseAll(dec);
        }
        out.addAll(NodeParser.parseAll(text));
        if (!out.isEmpty()) return out;
        return parseYaml(text);
    }

    static List<NodeParser.Node> parseYaml(String text) {
        List<NodeParser.Node> out = new ArrayList<>();
        Map<String, String> cur = null;
        boolean inProxies = false;
        for (String rawLine : text.split("[\\r\\n]+")) {
            String line = rawLine.replace("\t", "  ");
            String s = line.trim();
            if (s.startsWith("proxies:")) { inProxies = true; continue; }
            if (!inProxies) continue;
            if (s.isEmpty() || s.startsWith("#")) continue;
            // 新的顶层键结束 proxies 段
            if (!line.startsWith(" ") && !s.startsWith("-") && s.contains(":")) break;
            if (s.startsWith("-")) {
                if (cur != null) addNode(out, cur);
                cur = new LinkedHashMap<>();
                s = s.substring(1).trim();
                if (s.startsWith("{")) { // 流式
                    String inner = s.replaceAll("^\\{|\\}$", "");
                    for (String part : splitFlow(inner)) putKv(cur, part);
                    addNode(out, cur);
                    cur = null;
                    continue;
                }
                if (!s.isEmpty()) putKv(cur, s);
            } else if (cur != null) {
                putKv(cur, s);
            }
        }
        if (cur != null) addNode(out, cur);
        // 重名加序号
        Map<String, Integer> seen = new LinkedHashMap<>();
        for (NodeParser.Node n : out) {
            int c = seen.containsKey(n.name) ? seen.get(n.name) + 1 : 1;
            seen.put(n.name, c);
            if (c > 1) n.name = n.name + " " + c;
        }
        return out;
    }

    private static List<String> splitFlow(String inner) {
        List<String> parts = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQ = false; char q = 0;
        for (int i = 0; i < inner.length(); i++) {
            char ch = inner.charAt(i);
            if (inQ) { sb.append(ch); if (ch == q) inQ = false; }
            else if (ch == '"' || ch == '\'') { inQ = true; q = ch; sb.append(ch); }
            else if (ch == ',') { parts.add(sb.toString()); sb.setLength(0); }
            else sb.append(ch);
        }
        if (sb.length() > 0) parts.add(sb.toString());
        return parts;
    }

    private static void putKv(Map<String, String> m, String s) {
        int i = s.indexOf(':');
        if (i < 0) return;
        String k = s.substring(0, i).trim();
        String v = s.substring(i + 1).trim();
        if ((v.startsWith("\"") && v.endsWith("\"") && v.length() >= 2)
                || (v.startsWith("'") && v.endsWith("'") && v.length() >= 2))
            v = v.substring(1, v.length() - 1);
        if (k.equals("name") || k.equals("type") || k.equals("server") || k.equals("port"))
            m.put(k, v);
    }

    private static void addNode(List<NodeParser.Node> out, Map<String, String> m) {
        String server = m.get("server");
        if (server == null || server.isEmpty()) return;
        NodeParser.Node n = new NodeParser.Node();
        n.server = server;
        n.type = m.containsKey("type") ? m.get("type") : "clash";
        n.port = NodeParser.parseInt(m.containsKey("port") ? m.get("port") : "0", 0);
        n.name = m.containsKey("name") && !m.get("name").isEmpty() ? m.get("name") : n.type + "-" + server;
        n.raw = n.name + " (" + n.type + " " + server + ":" + n.port + ")";
        out.add(n);
    }

    public static boolean isUdp(NodeParser.Node n) {
        return "hysteria2".equals(n.type) || "hy2".equals(n.type) || "hysteria".equals(n.type)
                || "tuic".equals(n.type);
    }
}
