import com.nodespeed.app.NodeParser;
import com.nodespeed.app.YamlNodes;
import java.util.Base64;
import java.util.List;

/** 解析自测：链接 / YAML 块式 / 流式 / base64 订阅。样例均为虚构。 */
public class TestParse {
    static int pass = 0, fail = 0;
    static void check(String name, boolean ok) {
        System.out.println((ok ? "PASS " : "FAIL ") + name);
        if (ok) pass++; else fail++;
    }
    public static void main(String[] args) throws Exception {
        String vmessJson = "{\"v\":\"2\",\"ps\":\"vmess节点\",\"add\":\"vm.example.com\",\"port\":\"443\",\"id\":\"11111111-2222-3333-4444-555555555555\",\"aid\":\"0\",\"scy\":\"auto\",\"net\":\"ws\",\"tls\":\"tls\"}";
        String vmess = "vmess://" + Base64.getEncoder().encodeToString(vmessJson.getBytes("UTF-8"));
        String links = String.join("\n",
            "hysteria2://pass123@hy.example.com:8443?sni=www.example.com&insecure=1#hy2节点",
            "ss://" + Base64.getUrlEncoder().withoutPadding().encodeToString("aes-128-gcm:pw".getBytes("UTF-8")) + "@ss.example.com:8388#ss节点",
            "vless://11111111-2222-3333-4444-555555555555@vl.example.com:443?security=reality&sni=www.example.com#vless节点",
            "trojan://pw@tj.example.com:443?sni=tj.example.com#trojan节点",
            vmess,
            "这行是垃圾");
        List<NodeParser.Node> ns = YamlNodes.parseAll(links);
        check("链接解析5个", ns.size() == 5);
        check("hy2地址端口", ns.get(0).server.equals("hy.example.com") && ns.get(0).port == 8443);
        check("hy2判UDP", YamlNodes.isUdp(ns.get(0)));
        check("ss地址端口", ns.get(1).server.equals("ss.example.com") && ns.get(1).port == 8388);
        check("vless名称", ns.get(2).name.equals("vless节点"));
        check("vmess地址", ns.get(4).server.equals("vm.example.com") && ns.get(4).port == 443);
        check("raw保留", ns.get(0).raw.startsWith("hysteria2://"));

        String yaml = "mixed-port: 7890\nproxies:\n"
            + "  - name: \"香港01\"\n    type: hysteria2\n    server: hk.example.com\n    port: 8443\n    password: x\n"
            + "  - {name: 日本01, type: ss, server: jp.example.com, port: 8388, cipher: aes-128-gcm, password: y}\n"
            + "proxy-groups:\n  - name: 节点选择\n    type: select\n";
        List<NodeParser.Node> ys = YamlNodes.parseAll(yaml);
        check("YAML解析2个", ys.size() == 2);
        check("YAML块式", ys.get(0).name.equals("香港01") && ys.get(0).port == 8443);
        check("YAML流式", ys.get(1).name.equals("日本01") && ys.get(1).server.equals("jp.example.com"));

        String sub = Base64.getEncoder().encodeToString(links.getBytes("UTF-8"));
        check("base64订阅", YamlNodes.parseAll(sub).size() == 5);
        check("空输入", YamlNodes.parseAll("").isEmpty());
        check("垃圾输入", YamlNodes.parseAll("hello world").isEmpty());
        System.out.println(pass + "/" + (pass + fail) + " PASS");
        if (fail > 0) System.exit(1);
    }
}
