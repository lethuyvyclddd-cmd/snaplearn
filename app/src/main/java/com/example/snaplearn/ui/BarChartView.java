package com.example.snaplearn.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.Nullable;

import com.google.android.material.color.MaterialColors;

/**
 * Biểu đồ cột đơn giản (không dùng thư viện ngoài): mỗi cột là số lần nhận dạng của một ngày.
 * Màu lấy theo theme nên tự đổi theo chế độ sáng/tối.
 */
public class BarChartView extends View {

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private String[] labels = new String[0];
    private int[] values = new int[0];

    public BarChartView(Context context) {
        super(context);
        init();
    }

    public BarChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public BarChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        int primary = MaterialColors.getColor(getContext(),
                androidx.appcompat.R.attr.colorPrimary, Color.rgb(103, 80, 164));
        int muted = MaterialColors.getColor(getContext(),
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
        int outline = MaterialColors.getColor(getContext(),
                com.google.android.material.R.attr.colorOutlineVariant, Color.LTGRAY);

        barPaint.setColor(primary);
        axisPaint.setColor(outline);
        axisPaint.setStrokeWidth(dp(1));
        labelPaint.setColor(muted);
        labelPaint.setTextSize(sp(11));
        labelPaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setColor(primary);
        valuePaint.setTextSize(sp(12));
        valuePaint.setFakeBoldText(true);
        valuePaint.setTextAlign(Paint.Align.CENTER);
    }
    /** Đặt dữ liệu: {@code labels[i]} là nhãn dưới cột, {@code values[i]} là chiều cao cột. */
    public void setData(String[] labels, int[] values) {
        this.labels = labels;
        this.values = values;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int n = Math.min(values.length, labels.length);
        if (n == 0) return;

        float left = getPaddingLeft();
        float right = getWidth() - getPaddingRight();
        float labelH = sp(11) * 1.8f;
        float valueH = sp(12) * 1.6f;
        float chartTop = getPaddingTop() + valueH;
        float chartBottom = getHeight() - getPaddingBottom() - labelH;
        if (chartBottom <= chartTop) return;

        int max = 1;
        for (int i = 0; i < n; i++) max = Math.max(max, values[i]);

        float slot = (right - left) / n;
        float barW = slot * 0.55f;
        float radius = Math.min(barW / 3f, dp(8));

        canvas.drawLine(left, chartBottom, right, chartBottom, axisPaint);

        for (int i = 0; i < n; i++) {
            float cx = left + slot * (i + 0.5f);
            float barH = (chartBottom - chartTop) * values[i] / max;
            float top = chartBottom - Math.max(barH, dp(3)); // cột 0 vẫn hiện vạch mỏng
            rect.set(cx - barW / 2f, top, cx + barW / 2f, chartBottom);
            barPaint.setAlpha(values[i] > 0 ? 255 : 70);
            canvas.drawRoundRect(rect, radius, radius, barPaint);

            if (values[i] > 0) {
                canvas.drawText(String.valueOf(values[i]), cx, top - dp(4), valuePaint);
            }
            canvas.drawText(labels[i], cx, chartBottom + labelH * 0.75f, labelPaint);
        }
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }
}