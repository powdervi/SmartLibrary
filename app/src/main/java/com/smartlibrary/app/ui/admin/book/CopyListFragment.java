package com.smartlibrary.app.ui.admin.book;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputLayout;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentListBinding;
import com.smartlibrary.app.model.BookCopy;
import com.smartlibrary.app.model.CopyStatus;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.Forms;
import com.smartlibrary.app.ui.components.ListAdapterKit;
import com.smartlibrary.app.ui.components.ListScreen;
import com.smartlibrary.app.ui.components.Pills;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.BookViewModel;

/** Danh sách bản sao của một đầu sách + sheet thêm/sửa bản sao. */
public class CopyListFragment extends BaseFragment {
    private FragmentListBinding b;
    private BookViewModel vm;
    private BottomSheetDialog sheet;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentListBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        String bookId = arg("id");
        TopBar.setup(b.bar, true, "Bản sao", 0, v -> back());
        vm = new ViewModelProvider(this).get(BookViewModel.class);
        ListAdapterKit<BookCopy> adapter = new ListAdapterKit<BookCopy>(c -> c.id, c -> c.status + c.shelf, (e, c) -> {
            Entity.icon(e, R.drawable.ic_qr_code, R.color.sl_admin, R.color.sl_admin_soft);
            Entity.text(e, c.id, c.shelf, false);
            e.entTitle.setTypeface(android.graphics.Typeface.MONOSPACE);
            e.entPill.setVisibility(View.VISIBLE);
            Pills.copy(e.entPill, c.status);
        }).onClick((c, e) -> edit(bookId, c));
        ListScreen<BookCopy> ls = new ListScreen<>(b, adapter).fab("Thêm bản sao", v -> edit(bookId, null)).onQuery((q, f) -> vm.get(bookId));
        vm.book.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) b.bar.barTitle.setText("Bản sao · " + r.data.title); });
        vm.copies.observe(getViewLifecycleOwner(), r -> ls.render(r, R.drawable.ic_inventory, "Chưa có bản sao", "Thêm bản sao để sách có thể cho mượn.", null));
        vm.savedCopy().observe(getViewLifecycleOwner(), e -> {
            Result<BookCopy> r = e.take();
            if (r == null) return;
            if (r.isOk()) { if (sheet != null) sheet.dismiss(); toast("Đã lưu bản sao " + r.data.id); }
            else error(r.message);
        });
        observeData(ls::reload);
    }

    private void edit(String bookId, BookCopy c) {
        sheet = new BottomSheetDialog(requireContext());
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(requireContext(), 18);
        root.setPadding(pad, Ui.dp(requireContext(), 6), pad, pad);
        Steps.section(root, c == null ? "Thêm bản sao" : "Sửa bản sao");
        TextView idv = Steps.caption(root, c == null ? vm.nextCopyId(bookId) : c.id);
        idv.setTypeface(android.graphics.Typeface.MONOSPACE);
        TextInputLayout shelf = Forms.field(root, "Vị trí kệ (ví dụ Kệ C2 · Tầng 3)", c == null ? "" : c.shelf, android.text.InputType.TYPE_CLASS_TEXT);
        Steps.caption(root, "Tình trạng");
        String[] st = {CopyStatus.AVAILABLE.label, CopyStatus.DAMAGED.label, CopyStatus.LOST.label};
        ChipGroup g = Forms.chips(root, st, c == null ? CopyStatus.AVAILABLE.label : c.status.label);
        if (c != null && c.status == CopyStatus.BORROWED) {
            g.setVisibility(View.GONE);
            Steps.note(root, "Bản sao đang được mượn — chỉ đổi tình trạng sau khi trả.", Steps.Tone.AMBER);
        }
        MaterialButton save = (MaterialButton) getLayoutInflater().inflate(R.layout.btn_admin, root, false);
        save.setText("Lưu bản sao");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(requireContext(), 16);
        root.addView(save, lp);
        save.setOnClickListener(v -> {
            if (Forms.text(shelf).length() < 3) { shelf.setError("Nhập vị trí kệ"); return; }
            CopyStatus status = c != null && c.status == CopyStatus.BORROWED ? CopyStatus.BORROWED : CopyStatus.AVAILABLE;
            String sel = Forms.checked(g);
            for (CopyStatus x : CopyStatus.values()) if (x.label.equals(sel)) status = x;
            if (c != null && c.status == CopyStatus.BORROWED) status = CopyStatus.BORROWED;
            vm.saveCopy(bookId, c == null ? null : c.id, Forms.text(shelf), status);
        });
        sheet.setContentView(root);
        sheet.show();
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
