package dev.ralf.focusfirewall;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;

final class FocusWeekChartView extends View {
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint todayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint baselinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long[] epochDays = new long[7];
    private long[] protectedMillis = new long[7];

    FocusWeekChartView(Context context, int barColor, int todayColor,
                       int labelColor, int baselineColor) {
        super(context);
        barPaint.setColor(barColor);
        todayPaint.setColor(todayColor);
        labelPaint.setColor(labelColor);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTextSize(dp(11));
        labelPaint.setTypeface(android.graphics.Typeface.create(
                "sans", android.graphics.Typeface.BOLD));
        baselinePaint.setColor(baselineColor);
        baselinePaint.setStrokeWidth(dp(1));
        setContentDescription("Protected time over the last seven days");
    }

    void setData(long[] days, long[] values) {
        epochDays = days.clone();
        protectedMillis = values.clone();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float labelSpace = dp(24);
        float chartBottom = getHeight() - labelSpace;
        float chartTop = dp(8);
        canvas.drawLine(0f, chartBottom, getWidth(), chartBottom, baselinePaint);

        long max = 30L * 60L * 1_000L;
        for (long value : protectedMillis) {
            max = Math.max(max, value);
        }
        float cellWidth = getWidth() / 7f;
        float barWidth = Math.min(dp(24), cellWidth * 0.46f);
        float availableHeight = Math.max(1f, chartBottom - chartTop);
        for (int index = 0; index < 7; index++) {
            float centerX = cellWidth * index + cellWidth / 2f;
            float fraction = Math.min(1f, protectedMillis[index] / (float) max);
            if (protectedMillis[index] > 0L) {
                float barHeight = Math.max(dp(4), availableHeight * fraction);
                RectF bar = new RectF(centerX - barWidth / 2f, chartBottom - barHeight,
                        centerX + barWidth / 2f, chartBottom);
                canvas.drawRoundRect(bar, barWidth / 2f, barWidth / 2f,
                        index == 6 ? todayPaint : barPaint);
            }
            String day = LocalDate.ofEpochDay(epochDays[index]).getDayOfWeek()
                    .getDisplayName(TextStyle.NARROW, Locale.getDefault());
            canvas.drawText(day, centerX, getHeight() - dp(5), labelPaint);
        }
    }

    private float dp(int value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
