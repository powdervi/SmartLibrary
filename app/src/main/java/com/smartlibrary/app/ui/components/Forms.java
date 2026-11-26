package com.smartlibrary.app.ui.components;

import android.text.InputType;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputLayout;
import com.smartlibrary.app.R;

/** Dựng ô nhập và nhóm chip cho các form. */
public final class Forms {
    private Forms() {}

    public static TextInputLayout field(ViewGroup parent, String label, String value, int inputType) {
        TextInputLayout t = (TextInputLayout) LayoutInflater.from(parent.getContext()).inflate(R.layout.item_field, parent, false);
        t.setHint(label);
        if (t.getEditText() != null) {
            t.getEditText().setText(value);
            t.getEditText().setInputType(inputType == 0 ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS : inputType);
        }
        parent.addView(t);
        return t;
    }

    public static TextInputLayout readOnly(ViewGroup parent, String label, String value) {
        TextInputLayout t = field(parent, label, value, InputType.TYPE_CLASS_TEXT);
        t.setEnabled(false);
        return t;
    }

    public static String text(TextInputLayout t) {
        return t.getEditText() == null || t.getEditText().getText() == null ? "" : t.getEditText().getText().toString().trim();
    }

    public static ChipGroup chips(ViewGroup parent, String[] options, String selected) {
        ChipGroup g = new ChipGroup(parent.getContext());
        g.setSingleSelection(true);
        for (String o : options) {
            Chip c = (Chip) LayoutInflater.from(parent.getContext()).inflate(R.layout.item_chip, g, false);
            c.setId(android.view.View.generateViewId());
            c.setText(o);
            c.setChecked(o.equals(selected));
            g.addView(c);
        }
        parent.addView(g, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return g;
    }

    public static String checked(ChipGroup g) {
        Chip c = g.findViewById(g.getCheckedChipId());
        return c == null ? null : c.getText().toString();
    }
}
