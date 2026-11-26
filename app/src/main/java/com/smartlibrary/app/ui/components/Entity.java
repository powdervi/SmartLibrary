package com.smartlibrary.app.ui.components;

import android.content.res.ColorStateList;
import android.view.View;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.utils.Ui;

/** Cấu hình nhanh hàng danh sách chung (item_entity.xml). */
public final class Entity {
    private Entity() {}

    public static void reset(ItemEntityBinding b) {
        b.entAvatar.setVisibility(View.GONE);
        b.entCover.setVisibility(View.GONE);
        b.entIcon.setVisibility(View.GONE);
        b.entCardMini.setVisibility(View.GONE);
        b.entSub.setVisibility(View.GONE);
        b.entMeta.setVisibility(View.GONE);
        b.entPill.setVisibility(View.GONE);
        b.entAmountBox.setVisibility(View.GONE);
        b.entRadio.setVisibility(View.GONE);
        b.entChevron.setVisibility(View.GONE);
        b.entSub.setTypeface(android.graphics.Typeface.DEFAULT);
        b.getRoot().setActivated(false);
        b.getRoot().setAlpha(1f);
        b.getRoot().setBackgroundResource(R.drawable.bg_round14);
    }

    public static void avatar(ItemEntityBinding b, String initials, boolean round) {
        b.entAvatar.setVisibility(View.VISIBLE);
        b.entAvatar.setText(initials);
        b.entAvatar.setBackgroundResource(round ? R.drawable.bg_circle : R.drawable.bg_round12);
        Ui.tint(b.entAvatar, Ui.color(b.getRoot().getContext(), R.color.sl_green_soft));
    }

    public static void cover(ItemEntityBinding b, int bg, int fg, String title) {
        b.entCover.setVisibility(View.VISIBLE);
        b.entCover.setBook(bg, fg, title, null);
        b.entCover.setCompact(true, false);
    }

    public static void icon(ItemEntityBinding b, int icon, int fgRes, int bgRes) {
        b.entIcon.setVisibility(View.VISIBLE);
        b.entIcon.setImageResource(icon);
        b.entIcon.setImageTintList(ColorStateList.valueOf(Ui.color(b.getRoot().getContext(), fgRes)));
        Ui.tint(b.entIcon, Ui.color(b.getRoot().getContext(), bgRes));
    }

    public static void text(ItemEntityBinding b, CharSequence title, CharSequence sub, boolean monoSub) {
        b.entTitle.setText(title);
        if (sub != null) {
            b.entSub.setVisibility(View.VISIBLE);
            b.entSub.setText(sub);
            if (monoSub) b.entSub.setTypeface(android.graphics.Typeface.MONOSPACE);
        }
    }

    public static void meta(ItemEntityBinding b, CharSequence meta, int colorRes) {
        b.entMeta.setVisibility(View.VISIBLE);
        b.entMeta.setText(meta);
        b.entMeta.setTextColor(Ui.color(b.getRoot().getContext(), colorRes));
    }

    public static void amount(ItemEntityBinding b, CharSequence top, int topColor, CharSequence bottom, int bottomColor) {
        b.entAmountBox.setVisibility(View.VISIBLE);
        b.entAmount.setText(top);
        b.entAmount.setTextColor(Ui.color(b.getRoot().getContext(), topColor));
        b.entAmountSub.setText(bottom);
        b.entAmountSub.setTextColor(Ui.color(b.getRoot().getContext(), bottomColor));
    }

    public static void selectable(ItemEntityBinding b, boolean selected) {
        b.getRoot().setBackgroundResource(R.drawable.bg_select);
        b.getRoot().setActivated(selected);
        b.entRadio.setVisibility(View.VISIBLE);
        b.entRadio.setActivated(selected);
    }
}
