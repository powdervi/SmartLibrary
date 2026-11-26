package com.smartlibrary.app.ui.admin.wallet;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.databinding.ItemKpiBinding;
import com.smartlibrary.app.model.DashboardStats;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.Hero;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.WalletViewModel;

import java.util.ArrayList;
import java.util.List;

/** Số dư & nợ phạt tổng quan. */
public class FinOverviewFragment extends BaseFragment {
    private FragmentScrollBinding b;
    private GridLayout tiles;
    private LinearLayout debtList;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TopBar.setup(b.bar, true, "Số dư & nợ phạt", 0, v -> back());
        Hero.plain(b.scrollHero, true, 56);
        LinearLayout p = b.scrollContent;
        tiles = new GridLayout(requireContext());
        tiles.setColumnCount(2);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.topMargin = -Ui.dp(requireContext(), 60);
        p.addView(tiles, tl);
        LinearLayout row = new LinearLayout(requireContext());
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rl.topMargin = Ui.dp(requireContext(), 12);
        p.addView(row, rl);
        MaterialButton top = (MaterialButton) getLayoutInflater().inflate(R.layout.btn_admin, row, false);
        top.setText("Nạp tiền");
        top.setOnClickListener(v -> go(R.id.finance, args("mode", "topup")));
        row.addView(top, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        MaterialButton fine = (MaterialButton) getLayoutInflater().inflate(R.layout.btn_outline, row, false);
        fine.setText("Thanh toán phạt");
        fine.setOnClickListener(v -> go(R.id.finance, args("mode", "fine")));
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        fl.setMarginStart(Ui.dp(requireContext(), 10));
        row.addView(fine, fl);
        Steps.section(p, "Nợ theo thẻ");
        debtList = new LinearLayout(requireContext());
        debtList.setOrientation(LinearLayout.VERTICAL);
        p.addView(debtList);
        Steps.note(p, "Nợ trên 50.000đ chặn quyền mượn. Số dư tối đa mỗi thẻ 5.000.000đ.", Steps.Tone.GRAY);
        MaterialButton tx = (MaterialButton) getLayoutInflater().inflate(R.layout.btn_outline, p, false);
        tx.setText("Lịch sử giao dịch");
        tx.setOnClickListener(v -> go(R.id.txList));
        LinearLayout.LayoutParams xl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        xl.topMargin = Ui.dp(requireContext(), 12);
        p.addView(tx, xl);
        WalletViewModel vm = new ViewModelProvider(this).get(WalletViewModel.class);
        vm.stats.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) bindStats(r.data); });
        vm.cards.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) bindCards(r.data); });
        observeData(vm::overview);
    }

    private void tile(String label, String value, int color) {
        ItemKpiBinding k = ItemKpiBinding.inflate(getLayoutInflater(), tiles, true);
        k.kpiLabel.setText(label);
        k.kpiValue.setText(value);
        k.kpiValue.setTextSize(19);
        k.kpiValue.setTextColor(Ui.color(requireContext(), color));
        k.kpiIcon.setVisibility(View.GONE);
        k.kpiSub.setVisibility(View.GONE);
    }

    private void bindStats(DashboardStats s) {
        boolean first = tiles.getChildCount() == 0;
        tiles.removeAllViews();
        tile("Tổng số dư trên thẻ", Fmt.money(s.totalBalance), R.color.sl_green_text);
        tile("Tổng nợ phạt", Fmt.money(s.totalDebt), R.color.sl_red);
        tile("Nạp hôm nay", Fmt.money(s.topUpToday), R.color.sl_navy);
        tile("Thu phạt hôm nay", Fmt.money(s.finesToday), R.color.sl_navy);
        if (first) Ui.stagger(tiles, 0);
    }

    private void bindCards(List<SmartCard> cards) {
        debtList.removeAllViews();
        List<SmartCard> d = new ArrayList<>();
        for (SmartCard c : cards) if (c.debt > 0) d.add(c);
        d.sort((a, x) -> Long.compare(x.debt, a.debt));
        if (d.isEmpty()) Steps.caption(debtList, "Không có thẻ nào đang nợ phạt.");
        for (SmartCard c : d) {
            ItemEntityBinding e = Steps.entity(debtList);
            Entity.text(e, c.holderName, c.cardNo + " · số dư " + Fmt.money(c.balance), false);
            boolean over = c.debt > 50_000;
            Entity.amount(e, Fmt.money(c.debt), over ? R.color.sl_red : R.color.sl_amber, over ? "Chặn mượn" : "Dưới ngưỡng", over ? R.color.sl_red : R.color.sl_amber);
            e.getRoot().setOnClickListener(v -> go(R.id.finance, args("card", c.id, "mode", "fine")));
        }
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
