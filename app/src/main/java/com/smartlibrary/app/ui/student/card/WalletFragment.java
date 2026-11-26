package com.smartlibrary.app.ui.student.card;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.databinding.ItemStatBinding;
import com.smartlibrary.app.databinding.ViewHeroBinding;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.model.TxType;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.Hero;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.ui.components.TxStyle;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.StudentViewModel;

import java.util.List;

/** Số dư, nợ phạt và lịch sử giao dịch của sinh viên. */
public class WalletFragment extends BaseFragment {
    private FragmentScrollBinding b;
    private ViewHeroBinding hero;
    private ItemStatBinding debt, limit;
    private LinearLayout list;
    private String filter = "all";
    private List<LibraryTransaction> all;
    private long shown = -1;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        b.scrollRoot.setBackgroundColor(Ui.color(requireContext(), R.color.sl_white));
        TopBar.setup(b.bar, false, "Số dư & phí phạt", 0, v -> back());
        hero = Hero.add(b.scrollHero, false, null, "Số dư trên thẻ", null);
        hero.heroName.setTextSize(13);
        Ui.show(hero.heroBig, true);
        Ui.show(hero.heroBigSub, true);
        hero.heroBigSub.setText("Tối đa 5.000.000đ");
        LinearLayout p = b.scrollContent;
        p.setPadding(Ui.dp(requireContext(), 20), 0, Ui.dp(requireContext(), 20), Ui.dp(requireContext(), 20));
        LinearLayout tiles = new LinearLayout(requireContext());
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.topMargin = -Ui.dp(requireContext(), 16);
        p.addView(tiles, tl);
        debt = ItemStatBinding.inflate(getLayoutInflater(), tiles, true);
        tiles.addView(new View(requireContext()), new LinearLayout.LayoutParams(Ui.dp(requireContext(), 12), 1));
        limit = ItemStatBinding.inflate(getLayoutInflater(), tiles, true);
        debt.stLabel.setText("Nợ phạt");
        limit.stLabel.setText("Ngưỡng chặn mượn");
        limit.stValue.setText("50.000đ");
        Steps.note(p, "Nạp tiền và thanh toán phạt là hai giao dịch riêng, thực hiện tại quầy thủ thư và cần xác thực PIN.", Steps.Tone.GRAY);
        android.widget.TextView sec = Steps.section(p, "Giao dịch gần đây");
        sec.setTextColor(Ui.color(requireContext(), R.color.sl_green_heading));
        sec.setTextSize(18);
        ChipGroup chips = new ChipGroup(requireContext());
        chips.setSingleSelection(true);
        chips.setSelectionRequired(true);
        String[][] f = {{"all", "Tất cả"}, {"money", "Tiền"}, {"loan", "Mượn/Trả"}, {"pending", "Chờ đối soát"}};
        for (String[] x : f) {
            Chip c = (Chip) getLayoutInflater().inflate(R.layout.item_chip, chips, false);
            c.setId(View.generateViewId());
            c.setText(x[1]);
            c.setChecked(x[0].equals(filter));
            c.setOnClickListener(v -> { filter = x[0]; renderTx(); });
            chips.addView(c);
        }
        p.addView(chips);
        list = new LinearLayout(requireContext());
        list.setOrientation(LinearLayout.VERTICAL);
        p.addView(list);
        StudentViewModel vm = new ViewModelProvider(this).get(StudentViewModel.class);
        vm.card.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) bindCard(r.data); });
        vm.txs.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) { all = r.data; renderTx(); } });
        observeData(vm::refresh);
    }

    private void bindCard(SmartCard c) {
        Ui.countMoney(hero.heroBig, shown < 0 ? 0 : shown, c.balance);
        shown = c.balance;
        debt.stValue.setText(Fmt.money(c.debt));
        debt.stValue.setTextColor(Ui.color(requireContext(), c.debt > 0 ? R.color.sl_red : R.color.sl_text));
    }

    private void renderTx() {
        if (all == null) return;
        list.removeAllViews();
        int n = 0;
        for (LibraryTransaction t : all) {
            boolean ok;
            switch (filter) {
                case "money": ok = t.type == TxType.TOP_UP || t.type == TxType.PAY_FINE || (t.type == TxType.RETURN && t.fine > 0); break;
                case "loan": ok = t.type == TxType.BORROW || t.type == TxType.RETURN; break;
                case "pending": ok = t.status == com.smartlibrary.app.model.TxStatus.PENDING; break;
                default: ok = true;
            }
            if (!ok) continue;
            ItemEntityBinding e = Steps.entity(list);
            e.getRoot().setBackground(null);
            e.getRoot().setElevation(0);
            Entity.icon(e, TxStyle.icon(t.type), R.color.sl_green_dark, R.color.sl_green_softer);
            Entity.text(e, t.type.label, Fmt.time(t.time) + " · " + (t.detail == null ? "" : t.detail), false);
            Entity.amount(e, TxStyle.amount(t), TxStyle.amountColor(t), t.status.label,
                    t.status == com.smartlibrary.app.model.TxStatus.SUCCESS ? R.color.sl_green_text : (t.status == com.smartlibrary.app.model.TxStatus.PENDING ? R.color.sl_amber : R.color.sl_red));
            e.getRoot().setOnClickListener(v -> go(R.id.txDetail, args("id", t.id)));
            if (n++ < 8) Ui.slideIn(e.getRoot(), 30L * n);
        }
        if (n == 0) Steps.caption(list, "Không có giao dịch phù hợp.");
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
