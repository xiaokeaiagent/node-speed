package com.nodespeed.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

public class MainActivity extends Activity {
    private boolean dark;
    private final Handler main = new Handler(Looper.getMainLooper());
    private TextView statusPill, downTv, upTv, pingTv, batchStatus;
    private SpeedGaugeView gauge;
    private CurveView curve;
    private Button startBtn, batchBtn, copyFastBtn;
    private EditText nodesBox;
    private LinearLayout batchList, historyList;
    private ProgressBar batchProgress;
    private volatile boolean testing = false;
    private volatile boolean cancel = false;
    private volatile boolean batchBusy = false;
    private String exitInfo = "";
    private String fastestRaw = "";

    private int bg() { return dark ? Color.rgb(11, 13, 20) : Color.rgb(242, 244, 250); }
    private int card() { return dark ? Color.rgb(26, 29, 41) : Color.WHITE; }
    private int textMain() { return dark ? Color.rgb(245, 246, 250) : Color.rgb(21, 23, 34); }
    private int textSub() { return dark ? Color.rgb(158, 164, 182) : Color.rgb(104, 110, 128); }
    private int border() { return dark ? Color.rgb(44, 49, 67) : Color.rgb(226, 229, 242); }
    private int inputBg() { return dark ? Color.rgb(19, 22, 32) : Color.rgb(247, 248, 252); }
    private int innerBg() { return dark ? Color.rgb(32, 36, 52) : Color.rgb(246, 247, 252); }
    private static final int GREEN = Color.rgb(22, 163, 74);
    private static final int YELLOW = Color.rgb(217, 164, 0);
    private static final int RED = Color.rgb(220, 38, 38);
    private static final int GRAY = Color.rgb(148, 155, 175);
    private static final int INDIGO = Color.rgb(99, 102, 241);

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        getWindow().setStatusBarColor(Color.rgb(30, 27, 75));
        getWindow().setNavigationBarColor(bg());

        // 屏幕高度（dp）：仪表盘/曲线按屏高自适应，避免长屏/大字体下按钮被顶出屏幕
        float heightDp = getResources().getDisplayMetrics().heightPixels
                / getResources().getDisplayMetrics().density;
        int gaugeDp = (int) Math.max(186, Math.min(240, heightDp * 0.27f));
        int curveDp = heightDp < 720 ? 62 : 78;

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(bg());
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bg());
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(root);
        frame.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        setContentView(frame);

        // ===== 渐变头部 =====
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable grad = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(30, 27, 75), Color.rgb(99, 102, 241), Color.rgb(8, 145, 178)});
        grad.setCornerRadii(new float[]{0, 0, 0, 0, dp(32), dp(32), dp(32), dp(32)});
        header.setBackground(grad);
        header.setElevation(dp(10));
        header.setPadding(dp(24), dp(22), dp(24), dp(20));
        LinearLayout titleRow = hRow();
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(tv("节点测速", 26, Color.WHITE, true), weightLp(0, 0));
        TextView ver = tv("v1.0.2", 12, Color.WHITE, true);
        ver.setBackground(roundBg(Color.argb(56, 255, 255, 255), 999));
        ver.setPadding(dp(10), dp(4), dp(10), dp(4));
        titleRow.addView(ver);
        header.addView(titleRow);
        TextView sub = tv("连上节点测真实速度 · 批量测延迟挑最快", 13,
                Color.argb(228, 255, 255, 255), false);
        sub.setPadding(0, dp(5), 0, dp(11));
        header.addView(sub);
        statusPill = tv("出口：检测中…", 12.5f, Color.WHITE, true);
        statusPill.setBackground(roundBg(Color.argb(52, 255, 255, 255), 999));
        statusPill.setPadding(dp(14), dp(7), dp(14), dp(7));
        header.addView(statusPill, new LinearLayout.LayoutParams(-2, -2));
        root.addView(header);
        animateIn(header, 0);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), dp(14), dp(18), dp(148));
        root.addView(body);

        // ===== ① 当前连接测速 =====
        LinearLayout speedCard = makeCard();
        speedCard.addView(sectionTitle("① 当前连接测速"));
        speedCard.addView(hint("先连上 VPN / 节点，再点开始，测的就是这个节点的真实速度。"));
        gauge = new SpeedGaugeView(this, dark);
        LinearLayout gaugeWrap = new LinearLayout(this);
        gaugeWrap.setGravity(Gravity.CENTER);
        gaugeWrap.addView(gauge, new LinearLayout.LayoutParams(dp(gaugeDp), dp(gaugeDp)));
        speedCard.addView(gaugeWrap, lp(6, 0));
        curve = new CurveView(this, dark);
        curve.setBackground(roundBg(innerBg(), 18));
        speedCard.addView(curve, new LinearLayout.LayoutParams(-1, dp(curveDp)));
        LinearLayout stats = hRow();
        downTv = statBox(stats, "⬇ 下载", "—");
        upTv = statBox(stats, "⬆ 上传", "—");
        pingTv = statBox(stats, "📶 延迟", "—");
        speedCard.addView(stats, lp(12, 0));
        body.addView(speedCard);
        animateIn(speedCard, 90);

        // ===== ② 节点批量测延迟 =====
        LinearLayout batchCard = makeCard();
        batchCard.addView(sectionTitle("② 节点批量测延迟"));
        batchCard.addView(hint("粘贴一堆节点链接或 Clash 配置，一次测完自动排序，最快的排最前。链接只在本机处理，不上传。"));
        nodesBox = new EditText(this);
        nodesBox.setHint("粘贴节点链接，每行一个\n支持 hy2 / ss / vless / trojan / vmess\n也支持整段 Clash YAML");
        nodesBox.setMinLines(4);
        nodesBox.setGravity(Gravity.TOP);
        styleInput(nodesBox);
        batchCard.addView(nodesBox, lp(10, 0));
        LinearLayout brow = hRow();
        Button pasteBtn = chipButton("📋 粘贴");
        pasteBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                if (t != null && t.length() > 0) { nodesBox.setText(t); toast("已粘贴，点开始测延迟"); return; }
            }
            toast("剪贴板是空的");
        });
        batchBtn = primaryButton("⚡ 开始测延迟");
        batchBtn.setOnClickListener(v -> startBatch());
        brow.addView(pasteBtn, weightLp(0, dp(8)));
        brow.addView(batchBtn, weightLp(0, 0));
        batchCard.addView(brow, lp(12, 0));
        batchProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        batchProgress.setVisibility(View.GONE);
        batchCard.addView(batchProgress, lp(14, 0));
        batchStatus = tv("", 13, textSub(), true);
        batchStatus.setVisibility(View.GONE);
        batchCard.addView(batchStatus, lp(10, 0));
        batchList = new LinearLayout(this);
        batchList.setOrientation(LinearLayout.VERTICAL);
        batchCard.addView(batchList);
        copyFastBtn = chipButton("🏆 复制最快节点");
        copyFastBtn.setVisibility(View.GONE);
        copyFastBtn.setOnClickListener(v -> {
            if (fastestRaw.isEmpty()) return;
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("node", fastestRaw));
            toast("最快节点已复制");
        });
        batchCard.addView(copyFastBtn, lp(12, 0));
        body.addView(batchCard, lp(14, 0));
        animateIn(batchCard, 180);

        // ===== ③ 历史记录 =====
        LinearLayout histCard = makeCard();
        LinearLayout histHead = hRow();
        histHead.setGravity(Gravity.CENTER_VERTICAL);
        histHead.addView(sectionTitle("③ 历史记录"), weightLp(0, 0));
        Button clearBtn = chipButton("清空");
        clearBtn.setTextSize(13);
        clearBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        clearBtn.setOnClickListener(v -> {
            getSharedPreferences("history", MODE_PRIVATE).edit().clear().apply();
            renderHistory();
            toast("已清空");
        });
        histHead.addView(clearBtn);
        histCard.addView(histHead);
        historyList = new LinearLayout(this);
        historyList.setOrientation(LinearLayout.VERTICAL);
        histCard.addView(historyList, lp(8, 0));
        body.addView(histCard, lp(14, 0));
        animateIn(histCard, 270);

        // ===== 底部固定测速按钮：始终完整可见，不被内容顶出屏幕 =====
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setBackgroundColor(bg());
        bottomBar.setElevation(dp(12));
        bottomBar.setPadding(dp(18), dp(10), dp(18), dp(14));
        startBtn = primaryButton("▶  开始测速");
        startBtn.setTextSize(18);
        startBtn.setPadding(dp(20), dp(15), dp(20), dp(15));
        startBtn.setOnClickListener(v -> { if (testing) { cancel = true; } else startSpeedTest(); });
        TextView repoTv = tv("更多工具请去作者主页 github.com/xiaokeaiagent", 11.5f, textSub(), false);
        repoTv.setGravity(Gravity.CENTER);
        repoTv.setPadding(dp(8), dp(2), dp(8), dp(8));
        repoTv.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/xiaokeaiagent")));
            } catch (Exception ignored) { toast("打不开浏览器"); }
        });
        bottomBar.addView(repoTv, new LinearLayout.LayoutParams(-1, -2));
        bottomBar.addView(startBtn, new LinearLayout.LayoutParams(-1, -2));
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(-1, -2);
        barLp.gravity = Gravity.BOTTOM;
        frame.addView(bottomBar, barLp);
        // 导航栏/手势条留白：底部栏内边距叠加系统 inset
        frame.setOnApplyWindowInsetsListener((v, insets) -> {
            bottomBar.setPadding(dp(18), dp(10), dp(18),
                    dp(14) + insets.getSystemWindowInsetBottom());
            return insets;
        });

        renderHistory();
        fetchExit();
    }

    // ================= 当前连接测速 =================
    private void fetchExit() {
        new Thread(() -> {
            String info = exitInfoSync();
            main.post(() -> {
                exitInfo = info;
                statusPill.setText(info.isEmpty() ? "出口：测不出（检查网络）" : "出口：" + info);
            });
        }).start();
    }

    private String exitInfoSync() {
        try {
            String s = httpGet("http://ip-api.com/json/?fields=status,country,regionName,city,isp,query", 6000);
            JSONObject o = new JSONObject(s);
            if ("success".equals(o.optString("status"))) {
                String loc = joinNonEmpty(" ", o.optString("country"), o.optString("city"));
                return loc + " · " + o.optString("isp");
            }
        } catch (Exception ignored) { }
        try {
            String s = httpGet("https://ipwho.is/", 6000);
            JSONObject o = new JSONObject(s);
            if (o.optBoolean("success")) {
                String loc = joinNonEmpty(" ", o.optString("country"), o.optString("city"));
                String isp = o.optJSONObject("connection") != null
                        ? o.optJSONObject("connection").optString("isp") : "";
                return isp.isEmpty() ? loc : loc + " · " + isp;
            }
        } catch (Exception ignored) { }
        return "";
    }

    private void startSpeedTest() {
        testing = true;
        cancel = false;
        startBtn.setText("⏹  停止");
        gauge.reset();
        curve.clear();
        downTv.setText("—"); upTv.setText("—"); pingTv.setText("—");
        new Thread(() -> {
            try {
                // 出口
                main.post(() -> gauge.setPhase("检测出口…"));
                String info = exitInfoSync();
                if (!info.isEmpty()) main.post(() -> { exitInfo = info; statusPill.setText("出口：" + info); });
                if (cancel) { finishTest("已停止"); return; }

                // 延迟
                main.post(() -> gauge.setPhase("测延迟…"));
                double[] ping = measurePing();
                if (cancel) { finishTest("已停止"); return; }
                final String pingText = ping == null ? "测不出"
                        : String.format(Locale.US, "%.0f ms", ping[0]);
                main.post(() -> pingTv.setText(ping == null ? "测不出"
                        : String.format(Locale.US, "%.0f ms\n抖动 %.0f", ping[0], ping[1])));

                // 下载
                main.post(() -> gauge.setPhase("⬇ 测下载速度…"));
                double down = measureDownload();
                if (cancel) { finishTest("已停止"); return; }
                main.post(() -> downTv.setText(down < 0 ? "测不出" : fmtMbps(down) + " Mbps"));

                // 上传
                main.post(() -> { gauge.setPhase("⬆ 测上传速度…"); gauge.reset(); curve.clear(); });
                double up = measureUpload();
                main.post(() -> upTv.setText(up < 0 ? "测不出" : fmtMbps(up) + " Mbps"));

                if (down < 0 && up < 0) { finishTest("测速失败，检查网络"); return; }
                main.post(() -> { gauge.setSpeed((float) Math.max(0, down)); gauge.setPhase("✅ 测速完成"); });
                saveHistory(down, up, pingText);
                finishTest(null);
            } catch (Exception e) {
                finishTest("测速失败，检查网络");
            }
        }).start();
    }

    private void finishTest(String phase) {
        main.post(() -> {
            testing = false;
            startBtn.setText("▶  开始测速");
            if (phase != null) { gauge.setPhase(phase); gauge.setSpeed(0); }
        });
    }

    /** 延迟：多次 HTTPS 请求计时，返回 {平均, 抖动}，失败 null。 */
    private double[] measurePing() {
        List<Double> ts = new ArrayList<>();
        for (int i = 0; i < 8 && !cancel; i++) {
            long t0 = System.nanoTime();
            try {
                httpGet("https://speed.cloudflare.com/cdn-cgi/trace", 5000);
                ts.add((System.nanoTime() - t0) / 1e6);
            } catch (Exception ignored) { }
        }
        if (ts.isEmpty()) return null;
        Collections.sort(ts);
        List<Double> core = ts.size() > 2 ? ts.subList(1, ts.size() - 1) : ts;
        double avg = 0; for (double v : core) avg += v; avg /= core.size();
        double jit = 0;
        for (int i = 1; i < core.size(); i++) jit += Math.abs(core.get(i) - core.get(i - 1));
        if (core.size() > 1) jit /= (core.size() - 1);
        return new double[]{avg, jit};
    }

    private double measureDownload() {
        final AtomicLong bytes = new AtomicLong(0);
        final long deadline = System.currentTimeMillis() + 9000;
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Thread th = new Thread(() -> {
                byte[] buf = new byte[65536];
                while (!cancel && System.currentTimeMillis() < deadline) {
                    HttpURLConnection c = null;
                    try {
                        c = (HttpURLConnection) new URL(
                                "https://speed.cloudflare.com/__down?bytes=25000000").openConnection();
                        c.setConnectTimeout(6000);
                        c.setReadTimeout(6000);
                        c.setRequestProperty("User-Agent", "NodeSpeed/1.0");
                        try (InputStream in = c.getInputStream()) {
                            int n;
                            while (!cancel && System.currentTimeMillis() < deadline
                                    && (n = in.read(buf)) > 0) bytes.addAndGet(n);
                        }
                    } catch (Exception e) {
                        try { Thread.sleep(300); } catch (InterruptedException ignored) { }
                    } finally { if (c != null) c.disconnect(); }
                }
            });
            th.setDaemon(true);
            threads.add(th);
            th.start();
        }
        double result = sampleSpeed(bytes, deadline, 1500);
        for (Thread th : threads) { try { th.join(1500); } catch (InterruptedException ignored) { } }
        return result;
    }

    private double measureUpload() {
        final AtomicLong bytes = new AtomicLong(0);
        final long deadline = System.currentTimeMillis() + 7000;
        final byte[] chunk = new byte[65536];
        for (int i = 0; i < chunk.length; i++) chunk[i] = (byte) (i * 31 + 7);
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Thread th = new Thread(() -> {
                while (!cancel && System.currentTimeMillis() < deadline) {
                    HttpURLConnection c = null;
                    try {
                        c = (HttpURLConnection) new URL("https://speed.cloudflare.com/__up").openConnection();
                        c.setConnectTimeout(6000);
                        c.setReadTimeout(8000);
                        c.setRequestMethod("POST");
                        c.setDoOutput(true);
                        c.setChunkedStreamingMode(65536);
                        c.setRequestProperty("Content-Type", "application/octet-stream");
                        c.setRequestProperty("User-Agent", "NodeSpeed/1.0");
                        try (OutputStream out = c.getOutputStream()) {
                            while (!cancel && System.currentTimeMillis() < deadline) {
                                out.write(chunk);
                                bytes.addAndGet(chunk.length);
                            }
                        }
                        c.getResponseCode();
                    } catch (Exception e) {
                        try { Thread.sleep(300); } catch (InterruptedException ignored) { }
                    } finally { if (c != null) c.disconnect(); }
                }
            });
            th.setDaemon(true);
            threads.add(th);
            th.start();
        }
        double result = sampleSpeed(bytes, deadline, 1200);
        for (Thread th : threads) { try { th.join(1500); } catch (InterruptedException ignored) { } }
        return result;
    }

    /** 采样：跳过热身期，之后用滚动窗口算实时速度推 UI，最终返回热身后平均。 */
    private double sampleSpeed(AtomicLong bytes, long deadline, long warmupMs) {
        long t0 = System.currentTimeMillis();
        List<long[]> samples = new ArrayList<>(); // {time, bytes}
        long warmBytes = -1, warmTime = 0;
        while (!cancel && System.currentTimeMillis() < deadline) {
            try { Thread.sleep(200); } catch (InterruptedException ignored) { }
            long now = System.currentTimeMillis();
            long b = bytes.get();
            samples.add(new long[]{now, b});
            while (samples.size() > 2 && now - samples.get(0)[0] > 2000) samples.remove(0);
            long[] first = samples.get(0);
            double mbps = (now > first[0])
                    ? (b - first[1]) * 8.0 / ((now - first[0]) / 1000.0) / 1e6 : 0;
            final float f = (float) mbps;
            main.post(() -> { gauge.setSpeed(f); curve.add(f); });
            if (warmBytes < 0 && now - t0 >= warmupMs) { warmBytes = b; warmTime = now; }
        }
        long now = System.currentTimeMillis();
        long b = bytes.get();
        if (b <= 0) return -1;
        if (warmBytes >= 0 && now > warmTime && b > warmBytes)
            return (b - warmBytes) * 8.0 / ((now - warmTime) / 1000.0) / 1e6;
        return b * 8.0 / Math.max(1, (now - t0) / 1000.0) / 1e6;
    }

    private static String fmtMbps(double v) {
        return v < 10 ? String.format(Locale.US, "%.1f", v) : String.format(Locale.US, "%.0f", v);
    }

    // ================= 批量测延迟 =================
    private static class NodeResult {
        NodeParser.Node node;
        long ms = -1; // -1 不通
    }

    private void startBatch() {
        if (batchBusy) return;
        String text = nodesBox.getText().toString().trim();
        if (text.isEmpty()) { toast("先粘贴节点链接"); shake(nodesBox); return; }
        List<NodeParser.Node> nodes = YamlNodes.parseAll(text);
        if (nodes.isEmpty()) { toast("没解析出节点，检查粘贴内容"); shake(nodesBox); return; }
        batchBusy = true;
        batchBtn.setText("测延迟中…");
        batchProgress.setVisibility(View.VISIBLE);
        batchProgress.setMax(nodes.size());
        batchProgress.setProgress(0);
        batchStatus.setVisibility(View.VISIBLE);
        batchStatus.setText("共 " + nodes.size() + " 个节点，测延迟中…");
        batchList.removeAllViews();
        copyFastBtn.setVisibility(View.GONE);
        fastestRaw = "";

        List<NodeResult> results = new ArrayList<>();
        for (NodeParser.Node n : nodes) { NodeResult r = new NodeResult(); r.node = n; results.add(r); }
        ExecutorService pool = Executors.newFixedThreadPool(16);
        final int[] done = {0};
        for (NodeResult r : results) {
            pool.execute(() -> {
                r.ms = tcpPing(r.node.server, r.node.port);
                synchronized (done) {
                    done[0]++;
                    final int d = done[0];
                    main.post(() -> {
                        batchProgress.setProgress(d);
                        batchStatus.setText("测延迟中… " + d + " / " + results.size());
                    });
                    if (d == results.size()) {
                        pool.shutdown();
                        main.post(() -> showBatchResults(results));
                    }
                }
            });
        }
    }

    /** TCP 连接测延迟，两次取最快；不通返回 -1。 */
    private long tcpPing(String host, int port) {
        if (host == null || host.isEmpty() || port <= 0 || port > 65535) return -1;
        long best = -1;
        for (int i = 0; i < 2; i++) {
            long t0 = System.nanoTime();
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(host, port), 3000);
                long ms = Math.max(1, (System.nanoTime() - t0) / 1000000);
                if (best < 0 || ms < best) best = ms;
            } catch (Exception ignored) { }
        }
        return best;
    }

    private void showBatchResults(List<NodeResult> results) {
        batchBusy = false;
        batchBtn.setText("⚡ 开始测延迟");
        batchProgress.setVisibility(View.GONE);
        Collections.sort(results, (a, b) -> {
            if (a.ms < 0 && b.ms < 0) return 0;
            if (a.ms < 0) return 1;
            if (b.ms < 0) return -1;
            return Long.compare(a.ms, b.ms);
        });
        int ok = 0;
        for (NodeResult r : results) if (r.ms >= 0) ok++;
        batchStatus.setText("测完：" + ok + " / " + results.size() + " 个通，最快排最前"
                + (results.stream().anyMatch(r -> YamlNodes.isUdp(r.node))
                ? "\nUDP 节点（hy2 等）为 TCP 探测，仅供参考" : ""));
        batchList.removeAllViews();
        int rank = 0;
        for (NodeResult r : results) {
            rank++;
            batchList.addView(nodeRow(rank, r), lp(rank == 1 ? 12 : 8, 0));
        }
        if (!results.isEmpty() && results.get(0).ms >= 0) {
            fastestRaw = results.get(0).node.raw;
            copyFastBtn.setVisibility(View.VISIBLE);
            copyFastBtn.setText("🏆 复制最快节点：" + results.get(0).node.name);
        }
    }

    private View nodeRow(int rank, NodeResult r) {
        LinearLayout row = hRow();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(roundBg(innerBg(), 18));
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        TextView rankTv = tv(rank == 1 && r.ms >= 0 ? "🏆" : String.valueOf(rank), 15, textSub(), true);
        rankTv.setGravity(Gravity.CENTER);
        row.addView(rankTv, new LinearLayout.LayoutParams(dp(36), -2));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(tv(r.node.name, 15, textMain(), true));
        String sub = r.node.type + " · " + r.node.server + ":" + r.node.port
                + (YamlNodes.isUdp(r.node) ? " · UDP" : "");
        TextView subTv = tv(sub, 12, textSub(), false);
        subTv.setPadding(0, dp(2), 0, 0);
        col.addView(subTv);
        row.addView(col, weightLp(0, 0));
        int color = r.ms < 0 ? RED : r.ms < 150 ? GREEN : r.ms < 400 ? YELLOW : RED;
        TextView msTv = tv(r.ms < 0 ? "不通" : r.ms + " ms", 17, color, true);
        row.addView(msTv);
        row.setOnClickListener(v -> {
            if (r.node.raw == null || r.node.raw.isEmpty()) return;
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("node", r.node.raw));
            toast("已复制：" + r.node.name);
        });
        animateIn(row, Math.min(rank, 10) * 40L);
        return row;
    }

    // ================= 历史 =================
    private void saveHistory(double down, double up, String pingText) {
        String time = new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date());
        String line = time + " · ⬇ " + (down < 0 ? "—" : fmtMbps(down)) + " Mbps · ⬆ "
                + (up < 0 ? "—" : fmtMbps(up)) + " Mbps · " + pingText
                + (exitInfo.isEmpty() ? "" : " · " + exitInfo);
        SharedPreferences sp = getSharedPreferences("history", MODE_PRIVATE);
        String old = sp.getString("list", "");
        String[] lines = old.isEmpty() ? new String[0] : old.split("\n");
        StringBuilder sb = new StringBuilder(line);
        for (int i = 0; i < Math.min(lines.length, 19); i++) sb.append("\n").append(lines[i]);
        sp.edit().putString("list", sb.toString()).apply();
        main.post(this::renderHistory);
    }

    private void renderHistory() {
        historyList.removeAllViews();
        String list = getSharedPreferences("history", MODE_PRIVATE).getString("list", "");
        if (list.isEmpty()) {
            historyList.addView(tv("还没有记录，测一次就有了。", 13, textSub(), false));
            return;
        }
        for (String line : list.split("\n")) {
            TextView t = tv(line, 13, textMain(), false);
            t.setBackground(roundBg(innerBg(), 14));
            t.setPadding(dp(12), dp(10), dp(12), dp(10));
            historyList.addView(t, lp(8, 0));
        }
    }

    // ================= 工具 =================
    private String httpGet(String url, int timeoutMs) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(timeoutMs);
        c.setReadTimeout(timeoutMs);
        c.setRequestProperty("User-Agent", "NodeSpeed/1.0");
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            return sb.toString();
        } finally { c.disconnect(); }
    }

    private static String joinNonEmpty(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p != null && !p.trim().isEmpty()) {
                if (sb.length() > 0) sb.append(sep);
                sb.append(p.trim());
            }
        }
        return sb.toString();
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView tv(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout hRow() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private LinearLayout.LayoutParams lp(int topDp, int bottomDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(topDp);
        p.bottomMargin = dp(bottomDp);
        return p;
    }

    private LinearLayout.LayoutParams weightLp(int topDp, int rightDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
        p.topMargin = dp(topDp);
        p.rightMargin = dp(rightDp);
        return p;
    }

    private GradientDrawable roundBg(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private LinearLayout makeCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = roundBg(card(), 24);
        g.setStroke(dp(1), border());
        c.setBackground(g);
        c.setElevation(dp(3));
        c.setPadding(dp(18), dp(17), dp(18), dp(17));
        return c;
    }

    private TextView sectionTitle(String s) { return tv(s, 18, textMain(), true); }

    private TextView hint(String s) {
        TextView t = tv(s, 13, textSub(), false);
        t.setPadding(0, dp(6), 0, 0);
        t.setLineSpacing(dp(3), 1f);
        return t;
    }

    private TextView statBox(LinearLayout parent, String label, String value) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(roundBg(innerBg(), 18));
        box.setPadding(dp(6), dp(10), dp(6), dp(10));
        box.addView(tv(label, 12.5f, textSub(), true));
        TextView v = tv(value, 16, textMain(), true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, dp(4), 0, 0);
        box.addView(v);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
        if (parent.getChildCount() > 0) p.leftMargin = dp(10);
        parent.addView(box, p);
        return v;
    }

    private void styleInput(EditText e) {
        e.setTextSize(14);
        e.setTextColor(textMain());
        e.setHintTextColor(textSub());
        GradientDrawable g = roundBg(inputBg(), 16);
        g.setStroke(dp(1), border());
        e.setBackground(g);
        e.setPadding(dp(16), dp(14), dp(16), dp(14));
    }

    private Button primaryButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(15);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.rgb(99, 102, 241), Color.rgb(168, 85, 247)});
        g.setCornerRadius(dp(999));
        b.setBackground(g);
        b.setElevation(dp(4));
        b.setPadding(dp(20), dp(13), dp(20), dp(13));
        pressAnim(b);
        return b;
    }

    private Button chipButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(15);
        b.setTextColor(INDIGO);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        GradientDrawable g = roundBg(dark ? Color.rgb(38, 42, 62) : Color.rgb(238, 240, 255), 999);
        g.setStroke(dp(1), border());
        b.setBackground(g);
        b.setPadding(dp(20), dp(13), dp(20), dp(13));
        pressAnim(b);
        return b;
    }

    private void pressAnim(View v) {
        v.setOnTouchListener((view, ev) -> {
            if (ev.getAction() == MotionEvent.ACTION_DOWN)
                view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start();
            else if (ev.getAction() == MotionEvent.ACTION_UP || ev.getAction() == MotionEvent.ACTION_CANCEL)
                view.animate().scaleX(1f).scaleY(1f).setDuration(220)
                        .setInterpolator(new OvershootInterpolator(2.2f)).start();
            return false;
        });
    }

    private void animateIn(View v, long delay) {
        v.setAlpha(0f);
        v.setTranslationY(dp(26));
        v.animate().alpha(1f).translationY(0).setStartDelay(delay).setDuration(520)
                .setInterpolator(new DecelerateInterpolator(1.6f)).start();
    }

    private void shake(View v) {
        v.animate().translationX(dp(8)).setDuration(50).withEndAction(() ->
                v.animate().translationX(-dp(8)).setDuration(50).withEndAction(() ->
                        v.animate().translationX(0).setDuration(50).start()).start()).start();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
