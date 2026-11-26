package com.smartlibrary.app.ui.admin.dashboard;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.MenuRows;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Ui;

/** "Thêm" — mọi phân hệ thủ thư. */
public class AdminMoreFragment extends BaseFragment {
    private FragmentScrollBinding b;

    @Override protected boolean topLevel() { return true; }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TopBar.setup(b.bar, true, "Thêm", 0, null);
        LinearLayout p = b.scrollContent;
        Steps.caption(p, "Tất cả phân hệ thủ thư.");
        LinearLayout g1 = MenuRows.group(p, 0);
        MenuRows.link(g1, R.drawable.ic_card, "Thẻ thông minh", false, v -> go(R.id.cards));
        MenuRows.link(g1, R.drawable.ic_card, "Phát hành thẻ mới", false, v -> go(R.id.issueCard));
        MenuRows.link(g1, R.drawable.ic_groups, "Bạn đọc", false, v -> go(R.id.patrons));
        MenuRows.link(g1, R.drawable.ic_inventory, "Kho sách & bản sao", false, v -> go(R.id.books));
        MenuRows.link(g1, R.drawable.ic_book, "Lượt mượn đang hoạt động", false, v -> go(R.id.activeLoans));
        MenuRows.link(g1, R.drawable.ic_assignment_return, "Trả sách", false, v -> go(R.id.returnBook));
        LinearLayout g2 = MenuRows.group(p, 14);
        MenuRows.link(g2, R.drawable.ic_bank, "Tài chính tổng quan", false, v -> go(R.id.finOverview));
        MenuRows.link(g2, R.drawable.ic_wallet, "Nạp tiền / Thanh toán phạt", false, v -> go(R.id.finance));
        MenuRows.link(g2, R.drawable.ic_receipt, "Nhật ký giao dịch", false, v -> go(R.id.txList));
        MenuRows.link(g2, R.drawable.ic_fact_check, "Trung tâm đối soát", false, v -> go(R.id.recon));
        LinearLayout g3 = MenuRows.group(p, 14);
        MenuRows.link(g3, R.drawable.ic_notifications, "Thông báo", false, v -> go(R.id.notifications));
        MenuRows.link(g3, R.drawable.ic_person, "Hồ sơ thủ thư", false, v -> go(R.id.adminProfile));
        MenuRows.link(g3, R.drawable.ic_settings, "Cài đặt & Chế độ Demo", false, v -> go(R.id.settings));
        MaterialButton out = (MaterialButton) getLayoutInflater().inflate(R.layout.btn_outline, p, false);
        out.setText(R.string.logout);
        out.setTextColor(Ui.color(requireContext(), R.color.sl_red));
        out.setStrokeColor(android.content.res.ColorStateList.valueOf(Ui.color(requireContext(), R.color.sl_red_border)));
        out.setOnClickListener(v -> logout());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(requireContext(), 20);
        p.addView(out, lp);
        Ui.stagger(p, 0);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
