package com.smartlibrary.app.ui.components;

import android.widget.TextView;

import com.smartlibrary.app.R;
import com.smartlibrary.app.model.CardStatus;
import com.smartlibrary.app.model.CopyStatus;
import com.smartlibrary.app.model.ReconIssue;
import com.smartlibrary.app.model.TxStatus;
import com.smartlibrary.app.utils.Ui;

/** Nhãn trạng thái dạng viên thuốc với màu ngữ nghĩa của thiết kế. */
public final class Pills {
    private Pills() {}

    public static void set(TextView tv, String text, int fgRes, int bgRes) {
        tv.setText(text);
        tv.setTextColor(Ui.color(tv.getContext(), fgRes));
        Ui.tint(tv, Ui.color(tv.getContext(), bgRes));
    }

    public static void ok(TextView tv, String text) { set(tv, text, R.color.sl_green_text, R.color.sl_ok_soft); }

    public static void warn(TextView tv, String text) { set(tv, text, R.color.sl_amber, R.color.sl_amber_soft); }

    public static void bad(TextView tv, String text) { set(tv, text, R.color.sl_red, R.color.sl_red_soft); }

    public static void neutral(TextView tv, String text) { set(tv, text, R.color.sl_text_body, R.color.sl_bg_gray); }

    public static void card(TextView tv, CardStatus s) {
        switch (s) {
            case ACTIVE: ok(tv, s.label); break;
            case EXPIRED: warn(tv, s.label); break;
            case UNISSUED: neutral(tv, s.label); break;
            default: bad(tv, s.label);
        }
    }

    public static void copy(TextView tv, CopyStatus s) {
        switch (s) {
            case AVAILABLE: ok(tv, s.label); break;
            case BORROWED: warn(tv, s.label); break;
            default: bad(tv, s.label);
        }
    }

    public static void tx(TextView tv, TxStatus s) {
        if (s == TxStatus.SUCCESS) ok(tv, s.label);
        else if (s == TxStatus.PENDING) warn(tv, s.label);
        else bad(tv, s.label);
    }

    public static void recon(TextView tv, ReconIssue.Status s) {
        switch (s) {
            case CONFIRMED: ok(tv, s.label); break;
            case OPEN: warn(tv, s.label); break;
            case INVESTIGATING: set(tv, s.label, R.color.sl_navy, R.color.sl_navy_soft); break;
            default: bad(tv, s.label);
        }
    }

    public static int cardColor(CardStatus s) {
        switch (s) {
            case ACTIVE: return R.color.sl_green_text;
            case EXPIRED: return R.color.sl_amber;
            case UNISSUED: return R.color.sl_text_muted;
            default: return R.color.sl_red;
        }
    }
}
