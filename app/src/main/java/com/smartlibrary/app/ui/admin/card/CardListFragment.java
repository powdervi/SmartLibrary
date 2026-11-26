package com.smartlibrary.app.ui.admin.card;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentListBinding;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.ListAdapterKit;
import com.smartlibrary.app.ui.components.ListScreen;
import com.smartlibrary.app.ui.components.Pills;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.viewmodel.CardViewModel;

/** Danh sách thẻ thông minh ảo. */
public class CardListFragment extends BaseFragment {
    private FragmentListBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentListBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TopBar.setup(b.bar, true, "Thẻ thông minh", 0, v -> back());
        TopBar.action(b.bar, R.drawable.ic_add, "Phát hành thẻ", v -> go(R.id.issueCard));
        CardViewModel vm = new ViewModelProvider(this).get(CardViewModel.class);
        ListAdapterKit<SmartCard> adapter = new ListAdapterKit<SmartCard>(c -> c.id,
                c -> c.status + "|" + c.holderName + "|" + c.expiresAt + "|" + c.balance + "|" + c.debt, (e, c) -> {
            e.entCardMini.setVisibility(View.VISIBLE);
            Entity.text(e, c.cardNo, (c.holderName == null ? "Chưa phát hành" : c.holderName) + (c.expiresAt > 0 ? " · HSD " + Fmt.date(c.expiresAt) : ""), false);
            e.entTitle.setTypeface(android.graphics.Typeface.MONOSPACE);
            if (c.hasMismatch()) Entity.meta(e, "Lệch bộ đếm " + Fmt.counter(c.counter) + "/" + Fmt.counter(c.journalCounter), R.color.sl_red);
            e.entPill.setVisibility(View.VISIBLE);
            Pills.card(e.entPill, c.status);
        }).onClick((c, e) -> go(R.id.cardDetail, args("id", c.id)));
        ListScreen<SmartCard> ls = new ListScreen<>(b, adapter)
                .search("Tìm theo mã thẻ, tên, MSSV")
                .chips(new String[][]{{"all", "Tất cả"}, {"ACTIVE", "Hoạt động"}, {"PIN_BLOCKED", "Khóa PIN"}, {"EXPIRED", "Hết hạn"}, {"REVOKED", "Thu hồi"}, {"UNISSUED", "Thẻ trắng"}}, arg("filter"))
                .onQuery(vm::list);
        vm.cards.observe(getViewLifecycleOwner(), r -> ls.render(r, R.drawable.ic_card, "Không có thẻ ở trạng thái này", "Chọn bộ lọc khác để xem danh sách.", null));
        observeData(ls::reload);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
