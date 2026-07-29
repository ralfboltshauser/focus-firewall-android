package dev.ralf.focusfirewall;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

final class UnlockProgressView extends View {
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float progress;

    UnlockProgressView(Context context, int trackColor, int fillColor) {
        super(context);
        trackPaint.setColor(trackColor);
        fillPaint.setColor(fillColor);
        setContentDescription("Unlock hold progress");
    }

    void setProgress(float value) {
        progress = Math.max(0f, Math.min(1f, value));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float centerY = getHeight() / 2f;
        float trackHeight = Math.max(4f, getHeight() * 0.34f);
        float radius = trackHeight / 2f;
        RectF track = new RectF(radius, centerY - radius,
                getWidth() - radius, centerY + radius);
        canvas.drawRoundRect(track, radius, radius, trackPaint);

        if (progress <= 0f) {
            return;
        }
        float availableWidth = Math.max(0f, track.width());
        float fillRight = track.left + availableWidth * progress;
        RectF fill = new RectF(track.left, track.top, Math.max(track.left + trackHeight, fillRight),
                track.bottom);
        fill.right = Math.min(fill.right, track.right);
        canvas.drawRoundRect(fill, radius, radius, fillPaint);
        canvas.drawCircle(fillRight, centerY, getHeight() * 0.38f, fillPaint);
    }
}
