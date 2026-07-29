package dev.ralf.focusfirewall;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

final class ShieldStatusView extends View {
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shieldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint checkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int accent;
    private final int soft;
    private final int hairline;
    private final int ink;
    private boolean active = true;
    private boolean paused;

    ShieldStatusView(Context context, int accent, int soft, int hairline, int ink) {
        super(context);
        this.accent = accent;
        this.soft = soft;
        this.hairline = hairline;
        this.ink = ink;
        ringPaint.setStyle(Paint.Style.STROKE);
        shieldPaint.setStyle(Paint.Style.FILL);
        checkPaint.setStyle(Paint.Style.STROKE);
        checkPaint.setStrokeCap(Paint.Cap.ROUND);
        checkPaint.setStrokeJoin(Paint.Join.ROUND);
        setContentDescription("Firewall protection status");
    }

    void setState(boolean active, boolean paused) {
        this.active = active;
        this.paused = paused;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float outer = Math.min(getWidth(), getHeight()) * 0.43f;
        int stateColor = active ? accent : paused ? 0xFFF2C874 : 0xFF666D67;

        ringPaint.setColor(hairline);
        ringPaint.setStrokeWidth(dp(1));
        canvas.drawCircle(cx, cy, outer, ringPaint);
        canvas.drawCircle(cx, cy, outer * 0.72f, ringPaint);

        glowPaint.setColor(active ? soft : 0xFF171A18);
        canvas.drawCircle(cx, cy, outer * 0.53f, glowPaint);

        ringPaint.setColor(stateColor);
        ringPaint.setStrokeWidth(dp(2));
        RectF arc = new RectF(cx - outer, cy - outer, cx + outer, cy + outer);
        canvas.drawArc(arc, -88f, active ? 286f : paused ? 88f : 28f, false, ringPaint);

        float size = outer * 0.62f;
        Path shield = new Path();
        shield.moveTo(cx, cy - size * 0.68f);
        shield.lineTo(cx + size * 0.56f, cy - size * 0.43f);
        shield.lineTo(cx + size * 0.48f, cy + size * 0.22f);
        shield.quadTo(cx + size * 0.34f, cy + size * 0.64f, cx, cy + size * 0.82f);
        shield.quadTo(cx - size * 0.34f, cy + size * 0.64f, cx - size * 0.48f, cy + size * 0.22f);
        shield.lineTo(cx - size * 0.56f, cy - size * 0.43f);
        shield.close();
        shieldPaint.setColor(stateColor);
        canvas.drawPath(shield, shieldPaint);

        if (active) {
            checkPaint.setColor(0xFF070908);
            checkPaint.setStrokeWidth(dp(3));
            Path check = new Path();
            check.moveTo(cx - size * 0.21f, cy + size * 0.04f);
            check.lineTo(cx - size * 0.04f, cy + size * 0.22f);
            check.lineTo(cx + size * 0.25f, cy - size * 0.16f);
            canvas.drawPath(check, checkPaint);
        } else {
            checkPaint.setColor(ink);
            checkPaint.setStrokeWidth(dp(3));
            canvas.drawLine(cx - size * 0.18f, cy, cx + size * 0.18f, cy, checkPaint);
        }
    }

    private float dp(int value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
