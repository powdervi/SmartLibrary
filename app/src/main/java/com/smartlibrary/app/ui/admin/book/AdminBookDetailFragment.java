package com.smartlibrary.app.ui.admin.book;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.model.BookCopy;
import com.smartlibrary.app.model.CopyStatus;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.StateView;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.BookViewModel;

import java.util.List;

/** Chi tiết sách (quản trị): thống kê bản sao, thông tin, sửa / quản lý bản sao. */
public class AdminBookDetailFragment extends BaseFragment {
    private FragmentScrollBinding b;
    private Book book;
    private List<BookCopy> copies;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        String id = arg("id");
        TopBar.setup(b.bar, true, "Chi tiết sách", 0, v -> back());
        TopBar.action(b.bar, R.drawable.ic_edit, "Sửa sách", v -> go(R.id.bookForm, args("id", id)));
        Ui.show(b.scrollFooter, true);
        b.scrollSecondary.setVisibility(View.VISIBLE);
        b.scrollSecondary.setText("Sửa sách");
        b.scrollSecondary.setOnClickListener(v -> go(R.id.bookForm, args("id", id)));
        b.scrollPrimary.setText("Quản lý bản sao");
        b.scrollPrimary.setOnClickListener(v -> go(R.id.copies, args("id", id)));
        BookViewModel vm = new ViewModelProvider(this).get(BookViewModel.class);
        StateView state = new StateView(b.scrollState, () -> vm.get(id));
        state.loading();
        vm.book.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            if (!r.isOk()) { state.error(r.message); return; }
            state.content();
            book = r.data;
            render();
        });
        vm.copies.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) { copies = r.data; render(); } });
        observeData(() -> vm.get(id));
    }

    private void stat(LinearLayout row, String label, int value, int color) {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackgroundResource(R.drawable.bg_round12);
        box.setPadding(0, Ui.dp(requireContext(), 10), 0, Ui.dp(requireContext(), 10));
        TextView v = new TextView(requireContext());
        v.setText(String.valueOf(value)); v.setTextSize(20); v.setTextColor(Ui.color(requireContext(), color));
        TextView l = new TextView(requireContext());
        l.setText(label); l.setTextSize(10); l.setTextColor(Ui.color(requireContext(), R.color.sl_text_muted));
        box.addView(v); box.addView(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        if (row.getChildCount() > 0) lp.setMarginStart(Ui.dp(requireContext(), 8));
        row.addView(box, lp);
    }

    private void render() {
        if (book == null || copies == null) return;
        LinearLayout p = b.scrollContent;
        p.removeAllViews();
        ItemEntityBinding head = Steps.entity(p);
        head.getRoot().setBackground(null);
        head.getRoot().setElevation(0);
        Entity.cover(head, book.coverBg, book.coverFg, book.title);
        head.entCover.getLayoutParams().width = Ui.dp(requireContext(), 96);
        head.entCover.getLayoutParams().height = Ui.dp(requireContext(), 138);
        head.entCover.setCompact(true, true);
        Entity.text(head, book.title, book.author, false);
        head.entTitle.setTextSize(18);
        Entity.meta(head, copies.size() + " bản sao", R.color.sl_green_text);
        int avail = 0, out = 0, bad = 0;
        for (BookCopy c : copies) {
            if (c.status == CopyStatus.AVAILABLE) avail++; else if (c.status == CopyStatus.BORROWED) out++; else bad++;
        }
        LinearLayout row = new LinearLayout(requireContext());
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rl.topMargin = Ui.dp(requireContext(), 12);
        p.addView(row, rl);
        stat(row, "Tổng", copies.size(), R.color.sl_navy);
        stat(row, "Sẵn sàng", avail, R.color.sl_green_text);
        stat(row, "Đang mượn", out, R.color.sl_amber);
        stat(row, "Hư/mất", bad, R.color.sl_red);
        LinearLayout rows = Steps.infoCard(p, 12);
        Rows.mono(rows, "ISBN", book.isbn);
        Rows.add(rows, "Nhà xuất bản", book.publisher);
        Rows.add(rows, "Năm", String.valueOf(book.year));
        Rows.add(rows, "Số trang", String.valueOf(book.pages));
        Rows.add(rows, "Thể loại", book.category);
        StringBuilder st = new StringBuilder();
        for (int i = 0; i < 5; i++) st.append(i < book.rating ? "★" : "☆");
        Rows.add(rows, "Đánh giá", st, R.color.sl_green, false);
        Steps.note(p, book.description, Steps.Tone.GRAY);
        Ui.stagger(p, 0);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
