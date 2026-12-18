package com.proyectox.herreria;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Casilla para marcar con fondo blanco: cuadro blanco con orilla gris y, marcada, una palomita verde. Se pone a todas
 * las casillas de la app (CheckBox) para que se vean claras sobre el fondo oscuro.
 */
final class WhiteCheckDrawable extends Drawable {

    private final float dp;
    private boolean checked;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);

    WhiteCheckDrawable(float density) {
        this.dp = density;
        fill.setColor(Color.WHITE);
        fill.setStyle(Paint.Style.FILL);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(1.6f * density);
        tick.setColor(Color.parseColor("#16A34A"));
        tick.setStyle(Paint.Style.STROKE);
        tick.setStrokeWidth(2.6f * density);
        tick.setStrokeCap(Paint.Cap.ROUND);
        tick.setStrokeJoin(Paint.Join.ROUND);
    }

    /** Le pone la casilla blanca a un CheckBox. */
    static void apply(android.widget.CheckBox cb) {
        cb.setButtonDrawable(new WhiteCheckDrawable(cb.getResources().getDisplayMetrics().density));
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        float size = 20f * dp;
        float cx = b.left + b.width() / 2f;
        float cy = b.top + b.height() / 2f;
        RectF r = new RectF(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
        float rad = 3f * dp;
        c.drawRoundRect(r, rad, rad, fill);
        border.setColor(Color.parseColor(checked ? "#16A34A" : "#64748B"));
        c.drawRoundRect(r, rad, rad, border);
        if (checked) {
            Path p = new Path();
            p.moveTo(r.left + size * 0.22f, r.top + size * 0.52f);
            p.lineTo(r.left + size * 0.42f, r.top + size * 0.72f);
            p.lineTo(r.left + size * 0.79f, r.top + size * 0.30f);
            c.drawPath(p, tick);
        }
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean now = false;
        if (state != null) {
            for (int s : state) {
                if (s == android.R.attr.state_checked) now = true;
            }
        }
        if (now != checked) {
            checked = now;
            invalidateSelf();
            return true;
        }
        return false;
    }

    @Override
    public int getIntrinsicWidth() {
        return Math.round(32f * dp);
    }

    @Override
    public int getIntrinsicHeight() {
        return Math.round(32f * dp);
    }

    @Override
    public void setAlpha(int alpha) {
        fill.setAlpha(alpha);
        border.setAlpha(alpha);
        tick.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        // No se usa.
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
