package com.nodespeed.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

/** 速度仪表盘：240° 大圆环渐变 + 平滑数字。满刻度自适应（100/500/1000 Mbps）。 */
public class SpeedGaugeView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint numPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint phasePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean dark;
    private float shown = 0f;      // 当前显示速度 Mbps（平滑）
    private float target = 0f;
    private float maxScale = 100f;
    private String phase = "点开始测速";
    private boolean running = false;

    public SpeedGaugeView(Context ctx, boolean dark) {
        super(ctx);
        this.dark = dark;
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeCap(Paint.Cap.ROUND);
        track.setColor(dark ? Color.rgb(42, 47, 66) : Color.rgb(230, 233, 246));
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeCap(Paint.Cap.ROUND);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeCap(Paint.Cap.ROUND);
        glow.setColor(Color.argb(46, 99, 102, 241));
        numPaint.setTextAlign(Paint.Align.CENTER);
        numPaint.setTypeface(Typeface.DEFAULT_BOLD);
        numPaint.setColor(dark ? Color.rgb(245, 246, 250) : Color.rgb(21, 23, 34));
        unitPaint.setTextAlign(Paint.Align.CENTER);
        unitPaint.setTypeface(Typeface.DEFAULT_BOLD);
        unitPaint.setColor(Color.rgb(99, 102, 241));
        phasePaint.setTextAlign(Paint.Align.CENTER);
        phasePaint.setColor(dark ? Color.rgb(158, 164, 182) : Color.rgb(104, 110, 128));
        tickPaint.setTextAlign(Paint.Align.CENTER);
        tickPaint.setColor(dark ? Color.rgb(120, 127, 150) : Color.rgb(150, 156, 178));
    }

    public void setPhase(String p) { phase = p; invalidate(); }
    public void setRunning(boolean r) { running = r; invalidate(); }

    public void setSpeed(float mbps) {
        target = Math.max(0f, mbps);
        if (target > maxScale * 0.92f) maxScale = target > 460 ? 1000f : 500f;
        invalidate();
    }

    public void reset() { target = 0f; maxScale = 100f; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        // 平滑逼近目标
        float diff = target - shown;
        if (Math.abs(diff) > 0.05f) {
            shown += diff * 0.16f;
            postInvalidateDelayed(16);
        } else shown = target;

        float w = getWidth(), h = getHeight();
        float size = Math.min(w, h);
        float cx = w / 2f, cy = h / 2f + size * 0.04f;
        float stroke = size * 0.075f;
        float r = size / 2f - stroke * 1.15f;
        RectF rect = new RectF(cx - r, cy - r, cx + r, cy + r);
        float start = 150f, sweep = 240f;
        track.setStrokeWidth(stroke);
        glow.setStrokeWidth(stroke * 1.9f);
        arc.setStrokeWidth(stroke);
        arc.setShader(new SweepGradient(cx, cy,
                new int[]{Color.rgb(99, 102, 241), Color.rgb(168, 85, 247),
                        Color.rgb(34, 211, 238), Color.rgb(99, 102, 241)},
                new float[]{0f, 0.45f, 0.85f, 1f}));
        c.drawArc(rect, start, sweep, false, track);
        float frac = Math.min(1f, shown / maxScale);
        if (frac > 0.004f) {
            c.drawArc(rect, start, sweep * frac, false, glow);
            c.drawArc(rect, start, sweep * frac, false, arc);
            // 端点光点
            double ang = Math.toRadians(start + sweep * frac);
            Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            dot.setColor(Color.WHITE);
            c.drawCircle(cx + (float) Math.cos(ang) * r, cy + (float) Math.sin(ang) * r, stroke * 0.34f, dot);
        }
        // 刻度 0 / 中 / 满
        tickPaint.setTextSize(size * 0.045f);
        drawTick(c, cx, cy, r + stroke * 0.95f, start, "0");
        drawTick(c, cx, cy, r + stroke * 0.95f, start + sweep / 2f, fmtScale(maxScale / 2f));
        drawTick(c, cx, cy, r + stroke * 0.95f, start + sweep, fmtScale(maxScale));

        numPaint.setTextSize(size * 0.27f);
        String num = shown < 10 ? String.format(Locale.US, "%.1f", shown)
                : String.format(Locale.US, "%.0f", shown);
        c.drawText(num, cx, cy + size * 0.055f, numPaint);
        unitPaint.setTextSize(size * 0.062f);
        c.drawText("Mbps", cx, cy + size * 0.145f, unitPaint);
        phasePaint.setTextSize(size * 0.055f);
        c.drawText(phase, cx, cy + size * 0.235f, phasePaint);
    }

    private void drawTick(Canvas c, float cx, float cy, float r, float deg, String s) {
        double a = Math.toRadians(deg);
        c.drawText(s, cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r + tickPaint.getTextSize() * 0.35f, tickPaint);
    }

    private static String fmtScale(float v) {
        return v >= 1000 ? "1G" : String.valueOf((int) v);
    }
}
