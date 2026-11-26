package com.smartlibrary.app.ui.admin.book;

import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputLayout;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.BookCoverView;
import com.smartlibrary.app.ui.components.Forms;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.BookViewModel;

/** Thêm / sửa đầu sách. Không có ảnh bìa → bìa chữ theo màu thể loại. */
public class BookFormFragment extends BaseFragment {
    private static final String[] CATS = {"Công nghệ", "Văn học", "Kinh tế", "Khoa học"};
    private static final String[][] COLORS = {{"#1F4E5F", "#F2D06B"}, {"#B83A3A", "#FCE9D6"}, {"#8C6D1F", "#FFF4E8"}, {"#33658A", "#FFFFFF"}};
    private FragmentScrollBinding b;
    private BookViewModel vm;
    private TextInputLayout fTitle, fAuthor, fIsbn, fPub, fYear, fPages, fCopies;
    private ChipGroup cats;
    private TextView catErr;
    private BookCoverView cover;
    private boolean built;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        String id = arg("id");
        TopBar.setup(b.bar, true, id == null ? "Thêm sách" : "Sửa sách", R.drawable.ic_close, v -> back());
        vm = new ViewModelProvider(this).get(BookViewModel.class);
        vm.savedBook().observe(getViewLifecycleOwner(), e -> {
            Result<Book> r = e.take();
            if (r == null) return;
            if (r.isOk()) { toast("Đã lưu sách \"" + r.data.title + "\""); back(); }
            else { error(r.message); Ui.shake(b.scrollContent); }
        });
        if (id == null) build(null);
        else {
            vm.book.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk() && !built) build(r.data); });
            vm.get(id);
        }
    }

    private int catIndex(String c) {
        for (int i = 0; i < CATS.length; i++) if (CATS[i].equals(c)) return i;
        return 0;
    }

    private void build(Book bk) {
        built = true;
        LinearLayout p = b.scrollContent;
        LinearLayout top = new LinearLayout(requireContext());
        top.setGravity(Gravity.CENTER_VERTICAL);
        cover = new BookCoverView(requireContext());
        top.addView(cover, new LinearLayout.LayoutParams(Ui.dp(requireContext(), 84), Ui.dp(requireContext(), 120)));
        TextView note = new TextView(requireContext());
        note.setText("Không có ảnh bìa, ứng dụng hiển thị bìa chữ theo màu thể loại.");
        note.setTextSize(12);
        note.setTextColor(Ui.color(requireContext(), R.color.sl_text_muted));
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        nl.setMarginStart(Ui.dp(requireContext(), 14));
        top.addView(note, nl);
        p.addView(top);
        Steps.gap(p, 14);
        fTitle = Forms.field(p, "Tên sách", bk == null ? "" : bk.title, 0);
        fAuthor = Forms.field(p, "Tác giả", bk == null ? "" : bk.author, 0);
        fIsbn = Forms.field(p, "ISBN", bk == null ? "" : bk.isbn, InputType.TYPE_CLASS_TEXT);
        fPub = Forms.field(p, "Nhà xuất bản", bk == null ? "" : bk.publisher, 0);
        fYear = Forms.field(p, "Năm xuất bản", bk == null ? "" : String.valueOf(bk.year), InputType.TYPE_CLASS_NUMBER);
        fPages = Forms.field(p, "Số trang", bk == null ? "" : String.valueOf(bk.pages), InputType.TYPE_CLASS_NUMBER);
        if (bk == null) fCopies = Forms.field(p, "Số bản sao ban đầu", "1", InputType.TYPE_CLASS_NUMBER);
        Steps.caption(p, "Thể loại");
        cats = Forms.chips(p, CATS, bk == null ? null : bk.category);
        catErr = Steps.caption(p, "");
        catErr.setTextColor(Ui.color(requireContext(), R.color.sl_red));
        cats.setOnCheckedStateChangeListener((g, ids) -> updateCover());
        fTitle.getEditText().addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void afterTextChanged(Editable s) { updateCover(); }
        });
        updateCover();
        Ui.show(b.scrollFooter, true);
        b.scrollPrimary.setText("Lưu sách");
        b.scrollPrimary.setOnClickListener(v -> save(bk));
        Ui.stagger(p, 0);
    }

    private void updateCover() {
        String c = Forms.checked(cats);
        String[] col = COLORS[catIndex(c)];
        cover.setBook(Color.parseColor(col[0]), Color.parseColor(col[1]), Forms.text(fTitle).isEmpty() ? "Tên sách" : Forms.text(fTitle), Forms.text(fAuthor));
    }

    private int num(TextInputLayout t) {
        try { return Integer.parseInt(Forms.text(t)); } catch (NumberFormatException e) { return -1; }
    }

    private void save(Book old) {
        boolean ok = true;
        if (Forms.text(fTitle).isEmpty()) { fTitle.setError("Nhập tên sách"); ok = false; } else fTitle.setError(null);
        if (Forms.text(fAuthor).isEmpty()) { fAuthor.setError("Nhập tác giả"); ok = false; } else fAuthor.setError(null);
        int year = num(fYear);
        if (year < 1900 || year > 2100) { fYear.setError("Năm không hợp lệ"); ok = false; } else fYear.setError(null);
        int pages = num(fPages);
        if (pages <= 0) { fPages.setError("Số trang phải lớn hơn 0"); ok = false; } else fPages.setError(null);
        int copies = fCopies == null ? 0 : num(fCopies);
        if (fCopies != null && (copies < 1 || copies > 20)) { fCopies.setError("Từ 1 đến 20 bản"); ok = false; }
        String cat = Forms.checked(cats);
        catErr.setText(cat == null ? "Chọn thể loại" : "");
        if (cat == null) ok = false;
        if (!ok) { Ui.shake(b.scrollContent); return; }
        Book bk = new Book();
        bk.id = old == null ? null : old.id;
        bk.title = Forms.text(fTitle); bk.author = Forms.text(fAuthor); bk.isbn = Forms.text(fIsbn); bk.publisher = Forms.text(fPub);
        bk.year = year; bk.pages = pages; bk.category = cat;
        bk.description = old == null ? null : old.description;
        String[] col = COLORS[catIndex(cat)];
        bk.coverBg = Color.parseColor(col[0]); bk.coverFg = Color.parseColor(col[1]);
        vm.saveBook(bk, copies);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
