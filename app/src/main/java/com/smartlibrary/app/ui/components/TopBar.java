package com.smartlibrary.app.ui.components;

import android.view.View;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ViewBarBinding;
import com.smartlibrary.app.utils.Ui;

/** Thanh tiêu đề 56dp theo thiết kế: xanh lá (sinh viên) hoặc xanh đậm (thủ thư). */
public final class TopBar {
    private TopBar() {}

    public static void setup(ViewBarBinding b, boolean admin, String title, int backIcon, View.OnClickListener back) {
        b.getRoot().setBackgroundColor(Ui.color(b.getRoot().getContext(), admin ? R.color.sl_admin : R.color.sl_green));
        b.barTitle.setText(title);
        if (back == null) {
            b.barBack.setVisibility(View.GONE);
        } else {
            b.barBack.setVisibility(View.VISIBLE);
            b.barBack.setImageResource(backIcon == 0 ? (admin ? R.drawable.ic_arrow_back : R.drawable.ic_chevron_left) : backIcon);
            b.barBack.setOnClickListener(back);
        }
        b.barMeta.setVisibility(View.GONE);
        b.barAction.setVisibility(View.GONE);
    }

    public static void centered(ViewBarBinding b, boolean admin, String title) {
        setup(b, admin, title, 0, null);
        b.barTitle.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        b.barTitle.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.ITALIC));
        b.barTitle.setTextSize(20);
    }

    public static void meta(ViewBarBinding b, String text) {
        b.barMeta.setVisibility(View.VISIBLE);
        b.barMeta.setText(text);
    }

    public static void action(ViewBarBinding b, int icon, String description, View.OnClickListener l) {
        b.barAction.setVisibility(View.VISIBLE);
        b.barAction.setImageResource(icon);
        b.barAction.setContentDescription(description);
        b.barAction.setOnClickListener(l);
    }
}
