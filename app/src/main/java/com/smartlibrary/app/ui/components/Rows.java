package com.smartlibrary.app.ui.components;

import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.smartlibrary.app.R;
import com.smartlibrary.app.utils.Ui;

/** Hàng "nhãn — giá trị" dùng cho các thẻ thông tin, biên lai. */
public final class Rows {
    private Rows() {}

    public static TextView add(ViewGroup parent, String key, CharSequence value) {
        return add(parent, key, value, 0, false);
    }

    public static TextView mono(ViewGroup parent, String key, CharSequence value) {
        return add(parent, key, value, 0, true);
    }

    public static TextView add(ViewGroup parent, String key, CharSequence value, int colorRes, boolean mono) {
        return addTo(parent, R.layout.item_row, key, value, colorRes, mono);
    }

    /** Hàng biên lai (không viền, khoảng cách 6dp). */
    public static TextView receipt(ViewGroup parent, String key, CharSequence value, int colorRes, boolean mono) {
        return addTo(parent, R.layout.item_row_tight, key, value, colorRes, mono);
    }

    private static TextView addTo(ViewGroup parent, int layout, String key, CharSequence value, int colorRes, boolean mono) {
        View row = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
        ((TextView) row.findViewById(R.id.row_key)).setText(key);
        TextView v = row.findViewById(R.id.row_value);
        v.setText(value == null ? "—" : value);
        if (colorRes != 0) v.setTextColor(Ui.color(parent.getContext(), colorRes));
        if (mono) v.setTypeface(Typeface.MONOSPACE);
        parent.addView(row);
        return v;
    }
}
