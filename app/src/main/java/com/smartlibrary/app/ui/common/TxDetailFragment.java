package com.smartlibrary.app.ui.common;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.TxStatus;
import com.smartlibrary.app.model.TxType;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.StateView;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.ui.components.TxStyle;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.SessionManager;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.TransactionViewModel;

/** Chi tiết giao dịch / biên lai điện tử (dùng chung hai vai trò). */
public class TxDetailFragment extends BaseFragment {
    private FragmentScrollBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        boolean admin = admin();
        if (!admin) b.scrollRoot.setBackgroundColor(Ui.color(requireContext(), R.color.sl_bg_note));
        TopBar.setup(b.bar, admin, "Chi tiết giao dịch", 0, v -> back());
        TransactionViewModel vm = new ViewModelProvider(this).get(TransactionViewModel.class);
        String id = arg("id");
        StateView state = new StateView(b.scrollState, () -> vm.get(id));
        state.loading();
        vm.tx.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            if (!r.isOk()) { state.error(r.message); return; }
            if (!admin && !SessionManager.get().readerId().equals(r.data.readerId)) {
                state.empty(R.drawable.ic_lock, "Không có quyền", "Bạn chỉ xem được giao dịch của chính mình.", null);
                return;
            }
            state.content();
            render(r.data, admin);
        });
        observeData(() -> vm.get(id));
    }

    public static void fillReceipt(LinearLayout rows, LibraryTransaction t, boolean admin) {
        Rows.receipt(rows, "Mã giao dịch", t.id, 0, true);
        Rows.receipt(rows, "Thời gian", Fmt.time(t.time), 0, false);
        Rows.receipt(rows, "Loại", t.type.label, 0, false);
        Rows.receipt(rows, "Thẻ", t.cardNo, 0, true);
        Rows.receipt(rows, "Chủ thẻ", t.readerName, 0, false);
        if (t.bookTitle != null) Rows.receipt(rows, "Sách", t.bookTitle, 0, false);
        if (t.copyId != null) Rows.receipt(rows, "Bản sao", t.copyId, 0, true);
        if (t.type == TxType.BORROW) Rows.receipt(rows, "Hạn trả", Fmt.date(t.dueAt), R.color.sl_green_text, false);
        if (t.type == TxType.RETURN) {
            Rows.receipt(rows, "Phí phạt", Fmt.money(t.fine), t.fine > 0 ? R.color.sl_red : 0, false);
            if (t.fine > 0) {
                Rows.receipt(rows, "Trừ từ số dư", Fmt.money(t.finePaidFromBalance), 0, false);
                Rows.receipt(rows, "Ghi vào nợ", Fmt.money(t.fineToDebt), 0, false);
            }
        }
        if (t.type == TxType.TOP_UP || t.type == TxType.PAY_FINE) Rows.receipt(rows, "Số tiền", Fmt.money(t.amount), 0, false);
        Rows.receipt(rows, "Số dư", Fmt.money(t.balanceBefore) + " → " + Fmt.money(t.balanceAfter), 0, false);
        Rows.receipt(rows, "Nợ phạt", Fmt.money(t.debtBefore) + " → " + Fmt.money(t.debtAfter), t.debtAfter > 0 ? R.color.sl_red : 0, false);
        if (t.type.writesCard) Rows.receipt(rows, "Bộ đếm thẻ", Fmt.counter(t.counterBefore) + " → " + Fmt.counter(t.counterAfter), 0, true);
        if (t.detail != null && t.type != TxType.BORROW) Rows.receipt(rows, "Nội dung", t.detail, 0, false);
        if (admin) Rows.receipt(rows, "Thủ thư", t.operator, 0, false);
        int st = t.status == TxStatus.SUCCESS ? R.color.sl_green_text : (t.status == TxStatus.PENDING ? R.color.sl_amber : R.color.sl_red);
        Rows.receipt(rows, "Trạng thái", t.status.label, st, false);
        if (t.note != null) Rows.receipt(rows, "Ghi chú", t.note, R.color.sl_text_muted, false);
    }

    private void render(LibraryTransaction t, boolean admin) {
        LinearLayout p = b.scrollContent;
        p.removeAllViews();
        if (t.status == TxStatus.PENDING) {
            TextView n = Steps.note(p, "Giao dịch cần đối soát — kết quả trên thẻ chưa được xác nhận." + (admin ? " Chạm để mở Trung tâm đối soát." : ""), Steps.Tone.AMBER);
            ((LinearLayout.LayoutParams) n.getLayoutParams()).topMargin = 0;
            ((LinearLayout.LayoutParams) n.getLayoutParams()).bottomMargin = Ui.dp(requireContext(), 12);
            if (admin) n.setOnClickListener(v -> go(R.id.recon));
        }
        LinearLayout head = new LinearLayout(requireContext());
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.setBackgroundResource(R.drawable.bg_round16);
        head.setElevation(Ui.dp(requireContext(), 6));
        int pad = Ui.dp(requireContext(), 20);
        head.setPadding(pad, pad, pad, pad);
        ImageView ic = new ImageView(requireContext());
        ic.setImageResource(TxStyle.icon(t.type));
        ic.setImageTintList(ColorStateList.valueOf(Ui.color(requireContext(), admin ? R.color.sl_admin : R.color.sl_green)));
        head.addView(ic, new LinearLayout.LayoutParams(Ui.dp(requireContext(), 30), Ui.dp(requireContext(), 30)));
        TextView type = new TextView(requireContext());
        type.setText(t.type.label);
        type.setTextSize(17);
        type.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        type.setTextColor(Ui.color(requireContext(), R.color.sl_text_strong));
        head.addView(type);
        TextView amt = new TextView(requireContext());
        amt.setText(TxStyle.amount(t));
        amt.setTextSize(30);
        amt.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        amt.setTextColor(Ui.color(requireContext(), TxStyle.amountColor(t)));
        head.addView(amt);
        p.addView(head);
        Ui.receiptIn(head, 0);
        LinearLayout rows = Steps.receipt(p, t.id, 150);
        fillReceipt(rows, t, admin);
        if (admin && t.cardId != null) {
            Ui.show(b.scrollFooter, true);
            b.scrollPrimary.setText("Xem thẻ " + t.cardNo);
            b.scrollPrimary.setOnClickListener(v -> go(R.id.cardDetail, args("id", t.cardId)));
        }
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
