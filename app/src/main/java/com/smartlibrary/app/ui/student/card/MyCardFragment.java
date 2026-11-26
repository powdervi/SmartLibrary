package com.smartlibrary.app.ui.student.card;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.CardStatus;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.MenuRows;
import com.smartlibrary.app.ui.components.Pills;
import com.smartlibrary.app.ui.components.SmartCardView;
import com.smartlibrary.app.ui.components.StateView;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.StudentViewModel;

/** Thẻ thư viện số + trạng thái bảo mật (dữ liệu đồng bộ từ Backend, không đọc chip trực tiếp). */
public class MyCardFragment extends BaseFragment {
    private FragmentScrollBinding b;
    private SmartCardView cardView;
    private LinearLayout security;

    @Override protected boolean topLevel() { return true; }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        b.scrollRoot.setBackgroundColor(Ui.color(requireContext(), R.color.sl_white));
        TopBar.centered(b.bar, false, "Thẻ thư viện");
        LinearLayout p = b.scrollContent;
        cardView = new SmartCardView(requireContext());
        cardView.setSubtitle("THƯ VIỆN TRƯỜNG ĐẠI HỌC");
        cardView.enableExpand();
        p.addView(cardView);
        Ui.pop(cardView, 0);
        Steps.caption(p, "Thông tin đồng bộ từ máy chủ thư viện (Backend). Ứng dụng không đọc trực tiếp thẻ thông minh và không thay thế thẻ vật lý khi mượn/trả.")
                .setGravity(android.view.Gravity.CENTER);
        ((LinearLayout.LayoutParams) p.getChildAt(1).getLayoutParams()).topMargin = Ui.dp(requireContext(), 10);
        android.widget.TextView sec = Steps.section(p, "Bảo mật & trạng thái thẻ");
        sec.setTextColor(Ui.color(requireContext(), R.color.sl_green_heading));
        sec.setTextSize(18);
        security = MenuRows.group(p, 0);
        MaterialButton wallet = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonStyle);
        wallet.setText("Số dư & phí phạt");
        wallet.setCornerRadius(Ui.dp(requireContext(), 14));
        wallet.setMinHeight(Ui.dp(requireContext(), 50));
        wallet.setBackgroundTintList(requireContext().getColorStateList(R.color.btn_student));
        wallet.setOnClickListener(v -> go(R.id.wallet));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(requireContext(), 18);
        p.addView(wallet, lp);

        StudentViewModel vm = new ViewModelProvider(this).get(StudentViewModel.class);
        StateView state = new StateView(b.scrollState, vm::refresh);
        vm.card.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            if (!r.isOk()) { state.error(r.message); return; }
            state.content();
            bind(r.data);
        });
        observeData(vm::refresh);
    }

    private void bind(SmartCard c) {
        cardView.bind(c);
        security.removeAllViews();
        long now = System.currentTimeMillis();
        MenuRows.value(security, R.drawable.ic_verified, "Trạng thái thẻ", c.status.label, Pills.cardColor(c.status), true);
        String pin = c.status == CardStatus.PIN_BLOCKED ? "Đã khóa · liên hệ thủ thư" : "Bình thường · " + c.pinTriesLeft + "/3 lần thử";
        MenuRows.value(security, R.drawable.ic_key, "PIN", pin, c.status == CardStatus.PIN_BLOCKED ? R.color.sl_red : R.color.sl_text, true);
        MenuRows.value(security, R.drawable.ic_lock, "PUK", c.pukUsed ? "Đã dùng · còn " + c.pukTriesLeft + "/5" : "Chưa sử dụng", R.color.sl_text, true);
        long left = (c.expiresAt - now) / LibraryRules.DAY;
        MenuRows.value(security, R.drawable.ic_event, "Hết hạn",
                Fmt.date(c.expiresAt) + (left >= 0 ? " · còn " + left + " ngày" : " · đã hết hạn"), left < 0 ? R.color.sl_amber : R.color.sl_text, true);
        MenuRows.value(security, R.drawable.ic_history, "Lịch sử trên thẻ", c.history.size() + "/30 bản ghi", R.color.sl_text, true);
        MenuRows.value(security, R.drawable.ic_sync, "Bộ đếm giao dịch", Fmt.counter(c.counter), R.color.sl_text, true);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
