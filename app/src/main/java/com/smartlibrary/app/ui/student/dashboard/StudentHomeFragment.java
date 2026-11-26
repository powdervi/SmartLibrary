package com.smartlibrary.app.ui.student.dashboard;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentStudentHomeBinding;
import com.smartlibrary.app.databinding.ItemBookTileBinding;
import com.smartlibrary.app.databinding.ItemCategoryBinding;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.SessionManager;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.StudentViewModel;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Trang chủ sinh viên (biến thể A của thiết kế). */
public class StudentHomeFragment extends BaseFragment {
    static final String[] CATS = {"Công nghệ", "Văn học", "Kinh tế", "Khoa học"};
    static final int[] CAT_ICONS = {R.drawable.ic_memory, R.drawable.ic_stories, R.drawable.ic_trending_up, R.drawable.ic_science};
    static final String[] CAT_COLORS = {"#1F4E5F", "#B83A3A", "#8C6D1F", "#33658A"};

    private FragmentStudentHomeBinding b;
    private StudentViewModel vm;
    private long shownBalance = -1, shownDebt = -1;
    private boolean entered;

    @Override protected boolean topLevel() { return true; }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentStudentHomeBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        vm = new ViewModelProvider(this).get(StudentViewModel.class);
        b.homeName.setText(SessionManager.get().user().displayName);
        b.homeSearch.setOnClickListener(v -> go(R.id.explore));
        b.homeCard.setOnClickListener(v -> go(R.id.myCard));
        b.statLoans.stLabel.setText("Đang mượn");
        b.statBalance.stLabel.setText("Số dư");
        b.statDebt.stLabel.setText("Nợ phạt");
        b.statLoans.getRoot().setOnClickListener(v -> go(R.id.myLoans));
        b.statBalance.getRoot().setOnClickListener(v -> go(R.id.wallet));
        b.statDebt.getRoot().setOnClickListener(v -> go(R.id.wallet));
        b.homeLoansAll.setOnClickListener(v -> go(R.id.myLoans));
        vm.card.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) bindCard(r.data); });
        vm.active.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) bindLoans(r.data); });
        vm.books.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) bindBooks(r.data); });
        observeData(() -> { vm.refresh(); vm.books(null, null); });
    }

    private void bindCard(SmartCard c) {
        b.homeCard.bind(c);
        // Hiệu ứng số dư thay đổi (khi thủ thư vừa giao dịch)
        Ui.countMoney(b.statBalance.stValue, shownBalance < 0 ? c.balance : shownBalance, c.balance);
        Ui.countMoney(b.statDebt.stValue, shownDebt < 0 ? c.debt : shownDebt, c.debt);
        b.statBalance.stValue.setTextColor(Ui.color(requireContext(), R.color.sl_green_text));
        b.statDebt.stValue.setTextColor(Ui.color(requireContext(), c.debt > 0 ? R.color.sl_red : R.color.sl_text));
        shownBalance = c.balance; shownDebt = c.debt;
        if (!entered) {
            entered = true;
            Ui.stagger(b.homeStats, 80);
            Ui.slideIn(b.homeCard, 60);
        }
    }

    private void bindLoans(List<Loan> loans) {
        long now = System.currentTimeMillis();
        b.statLoans.stValue.setText(loans.size() + "/" + LibraryRules.MAX_LOANS);
        b.homeLoansTitle.setText("Sách đang mượn (" + loans.size() + ")");
        Loan soonest = loans.isEmpty() ? null : loans.get(0);
        Ui.show(b.homeAlert, soonest != null);
        if (soonest != null) {
            boolean od = soonest.isOverdue(now);
            long days = (soonest.dueAt - now) / LibraryRules.DAY;
            b.homeAlertText.setText(od
                    ? soonest.bookTitle + " đã quá hạn " + LibraryRules.overdueDays(soonest.dueAt, now) + " ngày · phạt 2.000đ/ngày"
                    : soonest.bookTitle + " đến hạn trả " + Fmt.shortDate(soonest.dueAt) + " · còn " + Math.max(days, 0) + " ngày");
            b.homeAlert.setOnClickListener(v -> go(R.id.loanDetail, args("id", soonest.id)));
        }
        b.homeLoans.removeAllViews();
        for (Loan l : loans) {
            ItemBookTileBinding t = ItemBookTileBinding.inflate(getLayoutInflater(), b.homeLoans, true);
            t.tileCover.setBook(l.coverBg, l.coverFg, l.bookTitle, l.bookAuthor);
            t.tileTitle.setText(l.bookTitle);
            t.tileSub.setText("Hạn " + Fmt.shortDate(l.dueAt));
            t.tileSub.setTextColor(Ui.color(requireContext(), l.isOverdue(now) ? R.color.sl_red : R.color.sl_text_muted));
            t.getRoot().setOnClickListener(v -> go(R.id.loanDetail, args("id", l.id)));
        }
        Ui.show(b.homeLoansEmpty, loans.isEmpty());
    }

    private void bindBooks(List<Book> books) {
        b.homeNew.removeAllViews();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Book bk : books) {
            counts.put(bk.category, counts.containsKey(bk.category) ? counts.get(bk.category) + 1 : 1);
            if (!bk.isNew) continue;
            ItemBookTileBinding t = ItemBookTileBinding.inflate(getLayoutInflater(), b.homeNew, true);
            t.tileCover.setBook(bk.coverBg, bk.coverFg, bk.title, bk.author);
            t.tileTitle.setText(bk.title);
            t.tileSub.setText(bk.author);
            t.getRoot().setOnClickListener(v -> go(R.id.bookDetail, args("id", bk.id)));
        }
        b.homeCats.removeAllViews();
        for (int i = 0; i < CATS.length; i++) {
            String cat = CATS[i];
            ItemCategoryBinding cb = ItemCategoryBinding.inflate(getLayoutInflater(), b.homeCats, true);
            Ui.tint(cb.getRoot(), android.graphics.Color.parseColor(CAT_COLORS[i]));
            cb.catIcon.setImageResource(CAT_ICONS[i]);
            cb.catName.setText(cat);
            Integer n = counts.get(cat);
            cb.catCount.setText((n == null ? 0 : n) + " đầu sách");
            cb.getRoot().setOnClickListener(v -> go(R.id.explore, args("cat", cat)));
        }
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
