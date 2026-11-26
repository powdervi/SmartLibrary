package com.smartlibrary.app.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewOutlineProvider;

import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Bìa sách chữ theo thiết kế: nền màu thể loại, vạch nhỏ, tên sách (serif đậm), tác giả in hoa.
 * Dùng khi sách không có ảnh bìa.
 */
public class BookCoverView extends View {
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint authorPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private String title = "";
    private String author = "";
    private boolean showAuthor = true;
    private boolean compact;

    public BookCoverView(Context c) { this(c, null); }

    public BookCoverView(Context c, @Nullable AttributeSet a) {
        super(c, a);
        titlePaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        authorPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        authorPaint.setLetterSpacing(0.06f);
        setColors(Color.parseColor("#1F4E5F"), Color.parseColor("#F2D06B"));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius());
            }
        });
        setClipToOutline(true);
        setElevation(getResources().getDisplayMetrics().density * 4);
    }

    public void setBook(int bgColor, int fgColor, String t, String a) {
        setColors(bgColor, fgColor);
        title = t == null ? "" : t;
        author = a == null ? "" : a.toUpperCase(new Locale("vi"));
        setContentDescription(title);
        invalidate();
    }

    /** Ảnh thu nhỏ (danh sách): chỉ hiện màu hoặc tên ngắn. */
    public void setCompact(boolean compact, boolean showTitle) {
        this.compact = compact;
        this.showAuthor = !compact;
        if (!showTitle) title = "";
        invalidate();
    }

    private void setColors(int b, int f) {
        bg.setColor(b); bar.setColor(f); titlePaint.setColor(f); authorPaint.setColor(f);
        authorPaint.setAlpha(217);
    }

    private float radius() { return Math.max(6, getWidth() * 0.08f); }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        rect.set(0, 0, w, h);
        canvas.drawRoundRect(rect, radius(), radius(), bg);
        float pad = w * 0.09f;
        if (!compact) canvas.drawRect(pad, pad, pad + w * 0.18f, pad + Math.max(2, w * 0.022f), bar);
        if (!title.isEmpty()) {
            titlePaint.setTextSize(compact ? w * 0.15f : w * 0.12f);
            int lw = (int) (w - 2 * pad);
            StaticLayout sl = StaticLayout.Builder.obtain(title, 0, title.length(), titlePaint, lw)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0, 1.05f)
                    .setMaxLines(compact ? 4 : 5)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .build();
            float top = compact ? h - pad - sl.getHeight() : (h - sl.getHeight()) / 2f;
            canvas.save();
            canvas.translate(pad, top);
            sl.draw(canvas);
            canvas.restore();
        }
        if (showAuthor && !author.isEmpty()) {
            authorPaint.setTextSize(w * 0.062f);
            String a = TextUtils.ellipsize(author, authorPaint, w - 2 * pad, TextUtils.TruncateAt.END).toString();
            canvas.drawText(a, pad, h - pad, authorPaint);
        }
    }
}
