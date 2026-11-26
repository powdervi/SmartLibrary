package com.smartlibrary.app.ui.components;

import android.view.View;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ViewStateBinding;
import com.smartlibrary.app.utils.Ui;

/** Chuyển đổi trạng thái đang tải / rỗng / lỗi có hiệu ứng mờ dần. */
public class StateView {
    private final ViewStateBinding b;
    private boolean everLoaded;

    public StateView(ViewStateBinding b, Runnable retry) {
        this.b = b;
        b.stateButton.setOnClickListener(v -> { if (retry != null) retry.run(); });
    }

    /** Chỉ hiện spinner ở lần tải đầu để không nhấp nháy khi dữ liệu làm mới. */
    public void loading() {
        if (everLoaded) return;
        b.getRoot().setVisibility(View.VISIBLE);
        b.stateProgress.setVisibility(View.VISIBLE);
        b.stateBox.setVisibility(View.GONE);
    }

    public void content() {
        everLoaded = true;
        b.getRoot().setVisibility(View.GONE);
    }

    public void empty(int icon, String title, String msg, String action) {
        everLoaded = true;
        show(icon, R.color.sl_green, R.color.sl_green_softer, title, msg, action);
    }

    public void error(String msg) {
        show(R.drawable.ic_wifi_off, R.color.sl_red, R.color.sl_red_soft, "Không tải được dữ liệu", msg, "Thử lại");
    }

    private void show(int icon, int fg, int bg, String title, String msg, String action) {
        b.getRoot().setVisibility(View.VISIBLE);
        b.stateProgress.setVisibility(View.GONE);
        b.stateIcon.setImageResource(icon);
        b.stateIcon.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.color(b.getRoot().getContext(), fg)));
        Ui.tint(b.stateIconBg, Ui.color(b.getRoot().getContext(), bg));
        b.stateTitle.setText(title);
        b.stateMsg.setText(msg);
        Ui.show(b.stateButton, action != null);
        if (action != null) b.stateButton.setText(action);
        b.stateBox.setVisibility(View.VISIBLE);
        b.stateBox.startAnimation(android.view.animation.AnimationUtils.loadAnimation(b.getRoot().getContext(), R.anim.fade_in));
    }
}
