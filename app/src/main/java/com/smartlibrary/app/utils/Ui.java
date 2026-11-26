package com.smartlibrary.app.utils;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AnimationUtils;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.smartlibrary.app.R;

/** Tiện ích hiển thị và chuyển động dùng chung (tương ứng các @keyframes trong thiết kế). */
public final class Ui {
    private Ui() {}

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    public static int color(Context c, int res) { return ContextCompat.getColor(c, res); }

    public static void tint(View v, int color) { v.setBackgroundTintList(ColorStateList.valueOf(color)); }

    public static void show(View v, boolean visible) { v.setVisibility(visible ? View.VISIBLE : View.GONE); }

    /** slIn: các con lần lượt trượt lên + hiện dần (dashboard card entrance). */
    public static void stagger(ViewGroup parent, long startDelay) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View v = parent.getChildAt(i);
            if (v.getVisibility() != View.VISIBLE) continue;
            v.setAlpha(0f);
            v.setTranslationY(dp(v.getContext(), 14));
            v.animate().alpha(1f).translationY(0).setStartDelay(startDelay + i * 50L)
                    .setDuration(340).setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    public static void slideIn(View v, long delay) {
        v.setAlpha(0f);
        v.setTranslationY(dp(v.getContext(), 14));
        v.animate().alpha(1f).translationY(0).setStartDelay(delay).setDuration(320)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    public static void fadeIn(View v) {
        v.setAlpha(0f);
        v.setVisibility(View.VISIBLE);
        v.animate().alpha(1f).setDuration(220).start();
    }

    /** pop: scale .4 → 1.06 → 1 */
    public static void pop(View v, long delay) {
        v.setScaleX(0.4f); v.setScaleY(0.4f); v.setAlpha(0f);
        v.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(delay).setDuration(420)
                .setInterpolator(new OvershootInterpolator(1.6f)).start();
    }

    /** Lắc khi sai PIN / lỗi. */
    public static void shake(View v) { v.startAnimation(AnimationUtils.loadAnimation(v.getContext(), R.anim.shake)); }

    /** rcpt: biên lai "in" từ trên xuống. */
    public static void receiptIn(View v, long delay) {
        v.setAlpha(0f);
        v.setTranslationY(-dp(v.getContext(), 8));
        v.setScaleY(0.85f);
        v.setPivotY(0);
        v.animate().alpha(1f).translationY(0).scaleY(1f).setStartDelay(delay).setDuration(550)
                .setInterpolator(new DecelerateInterpolator(2f)).start();
    }

    /** Chạy dấu tích AnimatedVectorDrawable. */
    public static void playCheck(ImageView iv) {
        iv.setImageResource(R.drawable.avd_check);
        Drawable d = iv.getDrawable();
        if (d instanceof Animatable) ((Animatable) d).start();
    }

    /** Hiệu ứng số tiền chạy (balance change). */
    public static void countMoney(TextView tv, long from, long to) {
        if (from == to) { tv.setText(Fmt.money(to)); return; }
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(800);
        a.setInterpolator(new DecelerateInterpolator());
        a.addUpdateListener(an -> tv.setText(Fmt.money(from + Math.round((to - from) * (float) an.getAnimatedValue()))));
        a.start();
    }

    /** Hiệu ứng nảy cho icon bottom nav. */
    public static void bounce(View v) {
        v.setScaleX(0.82f); v.setScaleY(0.82f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(new OvershootInterpolator(3f)).start();
    }
}
