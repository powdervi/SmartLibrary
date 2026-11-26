package com.smartlibrary.app.ui.components;

import android.content.Context;
import android.content.res.ColorStateList;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.smartlibrary.app.R;
import com.smartlibrary.app.utils.Ui;

/**
 * Bàn phím PIN của thiết kế: hàng chấm + thông báo lỗi + gợi ý + lưới 3×4.
 * Không lưu giá trị ra ngoài view; chủ màn hình đọc qua value() rồi clear().
 */
public class PinPadView extends LinearLayout {
    public interface Listener { void onChanged(int length); }

    private final LinearLayout dots;
    private final TextView message;
    private final TextView hint;
    private final StringBuilder value = new StringBuilder();
    private int maxLen = 6;
    private Listener listener;

    public PinPadView(Context c) { this(c, null); }

    public PinPadView(Context c, @Nullable AttributeSet a) {
        super(c, a);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        dots = new LinearLayout(c);
        dots.setGravity(Gravity.CENTER);
        LayoutParams dl = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        dl.topMargin = Ui.dp(c, 18);
        dl.bottomMargin = Ui.dp(c, 10);
        addView(dots, dl);
        message = new TextView(c);
        message.setTextColor(Ui.color(c, R.color.sl_red));
        message.setTextSize(13);
        message.setGravity(Gravity.CENTER);
        message.setMinHeight(Ui.dp(c, 18));
        message.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        addView(message);
        hint = new TextView(c);
        hint.setTextColor(Ui.color(c, R.color.sl_text_muted));
        hint.setTextSize(12);
        hint.setGravity(Gravity.CENTER);
        addView(hint);
        addView(buildKeys(c));
        setMaxLength(6);
    }

    private GridLayout buildKeys(Context c) {
        GridLayout g = new GridLayout(c);
        g.setColumnCount(3);
        LayoutParams gl = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        gl.topMargin = Ui.dp(c, 12);
        g.setLayoutParams(gl);
        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "del"};
        int w = Ui.dp(c, 72), h = Ui.dp(c, 52), mx = Ui.dp(c, 9), my = Ui.dp(c, 5);
        for (String k : keys) {
            View key;
            if (k.equals("del")) {
                ImageView iv = new ImageView(c);
                iv.setImageResource(R.drawable.ic_backspace);
                iv.setImageTintList(ColorStateList.valueOf(Ui.color(c, R.color.sl_navy)));
                iv.setScaleType(ImageView.ScaleType.CENTER);
                iv.setContentDescription("Xóa");
                iv.setOnClickListener(v -> backspace());
                iv.setOnLongClickListener(v -> { clear(); return true; });
                key = iv;
            } else if (k.isEmpty()) {
                key = new View(c);
            } else {
                TextView tv = new TextView(c);
                tv.setText(k);
                tv.setTextSize(22);
                tv.setTextColor(Ui.color(c, R.color.sl_navy));
                tv.setGravity(Gravity.CENTER);
                tv.setOnClickListener(v -> type(k));
                key = tv;
            }
            if (!k.isEmpty()) {
                key.setBackgroundResource(R.drawable.bg_key);
                key.setStateListAnimator(android.animation.AnimatorInflater.loadStateListAnimator(c, R.animator.press_scale));
            }
            GridLayout.LayoutParams p = new GridLayout.LayoutParams();
            p.width = w; p.height = h;
            p.setMargins(mx, my, mx, my);
            g.addView(key, p);
        }
        return g;
    }

    public void setMaxLength(int n) {
        maxLen = n;
        dots.removeAllViews();
        int size = Ui.dp(getContext(), n > 6 ? 15 : 16);
        for (int i = 0; i < n; i++) {
            View d = new View(getContext());
            d.setBackgroundResource(R.drawable.bg_pin_dot);
            LayoutParams p = new LayoutParams(size, size);
            p.setMarginStart(i == 0 ? 0 : Ui.dp(getContext(), n > 6 ? 10 : 12));
            dots.addView(d, p);
        }
        clear();
    }

    public void setListener(Listener l) { listener = l; }

    public void setHint(CharSequence text) { hint.setText(text); }

    public void setMessage(CharSequence text) { message.setText(text); }

    public String value() { return value.toString(); }

    public int length() { return value.length(); }

    public void clear() {
        value.setLength(0);
        render(false);
        if (listener != null) listener.onChanged(0);
    }

    private void type(String d) {
        if (value.length() >= maxLen) return;
        value.append(d);
        message.setText("");
        render(false);
        View dot = dots.getChildAt(value.length() - 1);
        if (dot != null) {
            dot.setScaleX(1.25f); dot.setScaleY(1.25f);
            dot.animate().scaleX(1f).scaleY(1f).setDuration(150).start();
        }
        if (listener != null) listener.onChanged(value.length());
    }

    private void backspace() {
        if (value.length() == 0) return;
        value.setLength(value.length() - 1);
        render(false);
        if (listener != null) listener.onChanged(value.length());
    }

    private void render(boolean error) {
        for (int i = 0; i < dots.getChildCount(); i++) {
            View d = dots.getChildAt(i);
            d.setSelected(error);
            d.setActivated(i < value.length());
        }
    }

    /** Sai PIN: chấm đỏ + lắc, rồi xoá. */
    public void showError(CharSequence msg) {
        message.setText(msg);
        render(true);
        Ui.shake(dots);
        postDelayed(() -> { value.setLength(0); render(false); if (listener != null) listener.onChanged(0); }, 420);
    }

    public void setEnabledKeys(boolean enabled) {
        setAlpha(enabled ? 1f : 0.5f);
        setEnabled(enabled);
    }

    /** Khung giữ chỗ nhỏ để đặt PinPadView trong các bước wizard. */
    public static FrameLayout.LayoutParams centered() {
        return new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL);
    }
}
