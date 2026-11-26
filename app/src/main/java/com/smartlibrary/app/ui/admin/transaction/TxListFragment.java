package com.smartlibrary.app.ui.admin.transaction;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentListBinding;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.TxStatus;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.ListAdapterKit;
import com.smartlibrary.app.ui.components.ListScreen;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.ui.components.TxStyle;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.viewmodel.TransactionViewModel;

/** Nhật ký giao dịch dài hạn phía Backend. */
public class TxListFragment extends BaseFragment {
    private FragmentListBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentListBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TopBar.setup(b.bar, true, "Nhật ký giao dịch", 0, v -> back());
        TransactionViewModel vm = new ViewModelProvider(this).get(TransactionViewModel.class);
        ListAdapterKit<LibraryTransaction> adapter = new ListAdapterKit<LibraryTransaction>(t -> t.id, t -> t.status + "" + t.time, (e, t) -> {
            Entity.icon(e, TxStyle.icon(t.type), R.color.sl_admin, R.color.sl_admin_soft);
            Entity.text(e, t.type.label + "  " + t.id, t.readerName + " · " + Fmt.time(t.time), false);
            int st = t.status == TxStatus.SUCCESS ? R.color.sl_green_text : (t.status == TxStatus.PENDING ? R.color.sl_amber : R.color.sl_red);
            Entity.amount(e, TxStyle.amount(t), TxStyle.amountColor(t), t.status.label, st);
        }).onClick((t, e) -> go(R.id.txDetail, args("id", t.id)));
        ListScreen<LibraryTransaction> ls = new ListScreen<>(b, adapter)
                .chips(new String[][]{{"all", "Tất cả"}, {"loan", "Mượn/Trả"}, {"money", "Tiền"}, {"card", "Thẻ"}, {"pending", "Chờ đối soát"}}, null)
                .onQuery((q, f) -> vm.journal(f, null));
        vm.journal.observe(getViewLifecycleOwner(), r -> ls.render(r, R.drawable.ic_receipt, "Không có giao dịch", "Chưa có giao dịch nào thuộc nhóm này.",
                r != null && r.isOk() ? r.data.size() + " giao dịch" : null));
        observeData(ls::reload);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
