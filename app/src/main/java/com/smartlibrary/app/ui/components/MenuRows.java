package com.smartlibrary.app.ui.components;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ItemMenuBinding;
import com.smartlibrary.app.utils.Ui;

/** Hàng menu (icon + nhãn + chevron/công tắc). */
public final class MenuRows {
    public interface Toggle { void onToggle(boolean on); }

    private MenuRows() {}

    public static ItemMenuBinding link(ViewGroup parent, int icon, String label, boolean student, View.OnClickListener l) {
        ItemMenuBinding m = ItemMenuBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
        m.mIcon.setImageResource(icon);
        m.mIcon.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.color(parent.getContext(), student ? R.color.sl_green : R.color.sl_admin)));
        m.mLabel.setText(label);
        m.getRoot().setOnClickListener(l);
        return m;
    }

    public static ItemMenuBinding toggle(ViewGroup parent, String label, boolean on, boolean student, Toggle t) {
        ItemMenuBinding m = ItemMenuBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
        m.mIcon.setVisibility(View.GONE);
        m.mChevron.setVisibility(View.GONE);
        m.mLabel.setText(label);
        m.mLabel.setPadding(0, 0, 0, 0);
        m.mSwitch.setVisibility(View.VISIBLE);
        m.mSwitch.setChecked(on);
        int c = Ui.color(parent.getContext(), student ? R.color.sl_green : R.color.sl_admin);
        m.mSwitch.setTrackTintList(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}}, new int[]{c, Ui.color(parent.getContext(), R.color.sl_border_input)}));
        m.mSwitch.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.color(parent.getContext(), R.color.sl_white)));
        m.mSwitch.setOnCheckedChangeListener((v, checked) -> t.onToggle(checked));
        m.getRoot().setOnClickListener(v -> m.mSwitch.toggle());
        return m;
    }

    public static ItemMenuBinding value(ViewGroup parent, int icon, String label, String value, int colorRes, boolean student) {
        ItemMenuBinding m = link(parent, icon, label, student, null);
        m.mChevron.setVisibility(View.GONE);
        m.mValue.setVisibility(View.VISIBLE);
        m.mValue.setText(value);
        m.mValue.setTextColor(Ui.color(parent.getContext(), colorRes));
        m.getRoot().setClickable(false);
        return m;
    }

    /** Khung nhóm trắng bo góc chứa các hàng, có đường phân cách. */
    public static android.widget.LinearLayout group(ViewGroup parent, int topMarginDp) {
        return Steps.infoCard(parent, topMarginDp);
    }
}
