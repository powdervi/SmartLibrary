package com.smartlibrary.app.ui.components;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.DialogConfirmBinding;
import com.smartlibrary.app.utils.Ui;

/** Hộp thoại xác nhận theo thiết kế (icon tròn, tiêu đề, mô tả, lý do tùy chọn). */
public final class Dialogs {
    public interface OnOk { void ok(String reason); }

    private Dialogs() {}

    public static void confirm(Context c, int icon, boolean danger, String title, String msg, String okLabel, String[] reasons, OnOk ok) {
        DialogConfirmBinding b = DialogConfirmBinding.inflate(LayoutInflater.from(c));
        b.dlgIcon.setImageResource(icon);
        b.dlgIcon.setImageTintList(ColorStateList.valueOf(Ui.color(c, danger ? R.color.sl_red : R.color.sl_admin)));
        Ui.tint(b.dlgIcon, Ui.color(c, danger ? R.color.sl_red_soft : R.color.sl_admin_soft));
        b.dlgTitle.setText(title);
        b.dlgMsg.setText(msg);
        Ui.show(b.dlgReasonLabel, reasons != null);
        Ui.show(b.dlgReasons, reasons != null);
        if (reasons != null) {
            for (String r : reasons) {
                Chip chip = (Chip) LayoutInflater.from(c).inflate(R.layout.item_chip, b.dlgReasons, false);
                chip.setText(r);
                b.dlgReasons.addView(chip);
            }
        }
        AlertDialog d = new MaterialAlertDialogBuilder(c)
                .setView(b.getRoot())
                .setNegativeButton("Hủy", null)
                .setPositiveButton(okLabel, null)
                .create();
        d.setOnShowListener(x -> {
            Button pos = d.getButton(AlertDialog.BUTTON_POSITIVE);
            pos.setTextColor(Ui.color(c, danger ? R.color.sl_red : R.color.sl_admin));
            if (reasons != null) pos.setEnabled(false);
            b.dlgReasons.setOnCheckedStateChangeListener((g, ids) -> pos.setEnabled(!ids.isEmpty()));
            pos.setOnClickListener(v -> {
                String reason = null;
                if (reasons != null) {
                    View sel = b.dlgReasons.findViewById(b.dlgReasons.getCheckedChipId());
                    reason = sel instanceof Chip ? ((Chip) sel).getText().toString() : null;
                    if (reason == null) return;
                }
                d.dismiss();
                ok.ok(reason);
            });
        });
        d.show();
    }
}
