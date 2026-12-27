package com.nodespeed.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** 实时速度曲线：渐变填充 + 平滑折线。 */
public class CurveView extends View {
    private final List<Float> points = new ArrayList<>();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean dark;

    public CurveView(Context ctx, boolean dark) {
        super(ctx);
        this.dark = dark;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(5f);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setColor(Color.rgb(99, 102, 241));
        fill.setStyle(Paint.Style.FILL);
    }

    public void add(float mbps) {
        points.add(mbps);
        if (points.size() > 90) points.remove(0);
        invalidate();
    }

    public void clear() { points.clear(); invalidate(); }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth(), h = getHeight();
        // 网格线
        Paint grid = new Paint();
        grid.setColor(dark ? Color.argb(36, 255, 255, 255) : Color.argb(28, 21, 23, 34));
        grid.setStrokeWidth(2f);
        for (int i = 1; i <= 3; i++) c.drawLine(0, h * i / 4f, w, h * i / 4f, grid);
        if (points.size() < 2) return;
        float max = 10f;
        for (float p : points) max = Math.max(max, p);
        max *= 1.15f;
        Path path = new Path();
        float stepX = w / 89f;
        float x0 = w - stepX * (points.size() - 1);
        for (int i = 0; i < points.size(); i++) {
            float x = x0 + stepX * i;
            float y = h - (points.get(i) / max) * (h - 14f) - 6f;
            if (i == 0) path.moveTo(x, y);
            else {
                float px = x0 + stepX * (i - 1);
                float py = h - (points.get(i - 1) / max) * (h - 14f) - 6f;
                path.quadTo(px, py, (px + x) / 2f, (py + y) / 2f);
            }
            if (i == points.size() - 1) path.lineTo(x, y);
        }
        Path fillPath = new Path(path);
        fillPath.lineTo(w, h);
        fillPath.lineTo(x0, h);
        fillPath.close();
        fill.setShader(new LinearGradient(0, 0, 0, h,
                Color.argb(110, 99, 102, 241), Color.argb(8, 168, 85, 247), Shader.TileMode.CLAMP));
        c.drawPath(fillPath, fill);
        c.drawPath(path, line);
    }
}
