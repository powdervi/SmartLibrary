package com.smartlibrary.app.ui.components;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ItemCheckBinding;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.databinding.ViewReceiptBinding;
import com.smartlibrary.app.databinding.ViewSuccessBinding;
import com.smartlibrary.app.utils.Ui;

/** Khối dựng nội dung cho các bước wizard và màn hình chi tiết. */
public final class Steps {
    public enum Tone { GRAY, AMBER, RED, GREEN, ADMIN, BLUE }

    private Steps() {}

    private static LinearLayout.LayoutParams mt(Context c, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Ui.dp(c, top);
        return p;
    }

    public static TextView caption(ViewGroup parent, String text) {
        TextView t = new TextView(parent.getContext());
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(Ui.color(parent.getContext(), R.color.sl_text_muted));
        LinearLayout.LayoutParams p = mt(parent.getContext(), 0);
        p.bottomMargin = Ui.dp(parent.getContext(), 10);
        parent.addView(t, p);
        return t;
    }

    public static TextView section(ViewGroup parent, String text) {
        TextView t = new TextView(parent.getContext());
        t.setText(text);
        t.setTextSize(15);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextColor(Ui.color(parent.getContext(), R.color.sl_navy));
        LinearLayout.LayoutParams p = mt(parent.getContext(), 18);
        p.bottomMargin = Ui.dp(parent.getContext(), 10);
        parent.addView(t, p);
        return t;
    }

    /** Thẻ trắng bo 16dp chứa các hàng thông tin. */
    public static LinearLayout infoCard(ViewGroup parent, int topMargin) {
        LinearLayout l = new LinearLayout(parent.getContext());
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundResource(R.drawable.bg_round16);
        l.setElevation(Ui.dp(parent.getContext(), 1));
        l.setDividerDrawable(parent.getContext().getDrawable(R.drawable.divider));
        l.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        parent.addView(l, mt(parent.getContext(), topMargin));
        return l;
    }

    public static TextView note(ViewGroup parent, String text, Tone tone) {
        Context c = parent.getContext();
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(12);
        t.setLineSpacing(0, 1.3f);
        t.setBackgroundResource(R.drawable.bg_round14);
        int pad = Ui.dp(c, 12);
        t.setPadding(Ui.dp(c, 14), pad, Ui.dp(c, 14), pad);
        int bg, fg, icon;
        switch (tone) {
            case AMBER: bg = R.color.sl_amber_soft; fg = R.color.sl_amber_dark; icon = R.drawable.ic_info; break;
            case RED: bg = R.color.sl_red_soft; fg = R.color.sl_red_dark; icon = R.drawable.ic_error; break;
            case GREEN: bg = R.color.sl_ok_soft; fg = R.color.sl_green_dark; icon = R.drawable.ic_check_circle; break;
            case ADMIN: bg = R.color.sl_admin_soft; fg = R.color.sl_admin; icon = R.drawable.ic_verified; break;
            case BLUE: bg = R.color.sl_blue_soft; fg = R.color.sl_blue_dark; icon = R.drawable.ic_database; break;
            default: bg = R.color.sl_bg_gray; fg = R.color.sl_text_body; icon = 0;
        }
        Ui.tint(t, Ui.color(c, bg));
        t.setTextColor(Ui.color(c, fg));
        if (icon != 0) {
            t.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
            t.setCompoundDrawablePadding(Ui.dp(c, 10));
            t.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.color(c, fg)));
        }
        parent.addView(t, mt(c, 12));
        return t;
    }

    public static ViewSuccessBinding success(ViewGroup parent, String title, String sub) {
        ViewSuccessBinding s = ViewSuccessBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
        s.okTitle.setText(title);
        s.okSub.setText(sub);
        Ui.show(s.okSub, sub != null);
        Ui.pop(s.okCheck, 0);
        Ui.playCheck(s.okCheck);
        Ui.slideIn(s.okTitle, 380);
        return s;
    }

    /** Biên lai điện tử có đường răng cưa, hiệu ứng "in" ra. */
    public static LinearLayout receipt(ViewGroup parent, String no, long delay) {
        ViewReceiptBinding r = ViewReceiptBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
        r.rcNo.setText(no);
        Ui.receiptIn(r.getRoot(), delay);
        return r.rcRows;
    }

    public static ItemEntityBinding entity(ViewGroup parent) {
        ItemEntityBinding e = ItemEntityBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
        Entity.reset(e);
        return e;
    }

    public static ItemCheckBinding check(ViewGroup parent, String label, String value, boolean passed) {
        ItemCheckBinding c = ItemCheckBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
        c.ckLabel.setText(label);
        c.ckValue.setText(value);
        Context ctx = parent.getContext();
        c.ckIcon.setImageResource(passed ? R.drawable.ic_check : R.drawable.ic_close);
        Ui.tint(c.ckIcon, Ui.color(ctx, passed ? R.color.sl_green : R.color.sl_red));
        c.ckValue.setTextColor(Ui.color(ctx, passed ? R.color.sl_green_text : R.color.sl_red));
        return c;
    }

    /** Số tiền lớn ở giữa (Roboto Light 36–40sp). */
    public static TextView bigAmount(ViewGroup parent, String label, String value, int colorRes) {
        Context c = parent.getContext();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView l = new TextView(c);
        l.setText(label);
        l.setTextSize(13);
        l.setTextColor(Ui.color(c, R.color.sl_text_muted));
        TextView v = new TextView(c);
        v.setText(value);
        v.setTextSize(38);
        v.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        v.setTextColor(Ui.color(c, colorRes));
        l.setGravity(Gravity.CENTER);
        v.setGravity(Gravity.CENTER);
        box.addView(l);
        box.addView(v);
        LinearLayout.LayoutParams p = mt(c, 6);
        p.bottomMargin = Ui.dp(c, 12);
        parent.addView(box, p);
        return v;
    }

    public static View gap(ViewGroup parent, int dp) {
        View v = new View(parent.getContext());
        parent.addView(v, new LinearLayout.LayoutParams(1, Ui.dp(parent.getContext(), dp)));
        return v;
    }

    public static PinPadView pinPad(ViewGroup parent, String title, String sub, int max) {
        Context c = parent.getContext();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextSize(13);
        t.setTextColor(Ui.color(c, R.color.sl_text_muted));
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        if (sub != null) {
            TextView s = new TextView(c);
            s.setText(sub);
            s.setTextSize(16);
            s.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            s.setTextColor(Ui.color(c, R.color.sl_navy));
            s.setGravity(Gravity.CENTER);
            box.addView(s);
        }
        PinPadView pad = new PinPadView(c);
        pad.setMaxLength(max);
        box.addView(pad);
        parent.addView(box, mt(c, 0));
        return pad;
    }
}
