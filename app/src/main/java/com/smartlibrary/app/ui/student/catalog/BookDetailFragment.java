package com.smartlibrary.app.ui.student.catalog;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.transition.MaterialContainerTransform;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentBookDetailBinding;
import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.StateView;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.BookViewModel;

import java.util.HashSet;
import java.util.Set;

/** Chi tiết sách cho sinh viên (chỉ xem; mượn tại quầy). */
public class BookDetailFragment extends BaseFragment {
    /** Danh sách muốn đọc cục bộ trong phiên (tiện ích cho người xem). */
    private static final Set<String> WISH = new HashSet<>();
    private FragmentBookDetailBinding b;
    private BookViewModel vm;

    @Override
    public void onCreate(@Nullable Bundle s) {
        super.onCreate(s);
        MaterialContainerTransform t = new MaterialContainerTransform();
        t.setDrawingViewId(R.id.nav_host);
        t.setScrimColor(Color.TRANSPARENT);
        t.setDuration(420);
        setSharedElementEnterTransition(t);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentBookDetailBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        String id = arg("id");
        ViewCompat.setTransitionName(b.bdCover, "cover_" + id);
        b.bdBack.setOnClickListener(v -> back());
        b.bdSearch.setOnClickListener(v -> go(R.id.explore));
        vm = new ViewModelProvider(this).get(BookViewModel.class);
        StateView state = new StateView(b.bdState, () -> vm.get(id));
        state.loading();
        vm.book.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            if (!r.isOk()) { state.error(r.message); return; }
            state.content();
            bind(r.data);
        });
        observeData(() -> vm.get(id));
    }

    private void bind(Book bk) {
        boolean first = b.bdContent.getVisibility() != View.VISIBLE;
        b.bdContent.setVisibility(View.VISIBLE);
        b.bdCover.setBook(bk.coverBg, bk.coverFg, bk.title, bk.author);
        b.bdTitle.setText(bk.title);
        b.bdAuthor.setText(bk.author);
        b.bdRows.removeAllViews();
        StringBuilder stars = new StringBuilder();
        for (int i = 0; i < 5; i++) stars.append(i < bk.rating ? "★" : "☆");
        Rows.add(b.bdRows, "Đánh giá", stars, R.color.sl_green, false);
        Rows.add(b.bdRows, "Thể loại", bk.category);
        Rows.add(b.bdRows, "Bản sao", bk.totalCopies + " bản · " + bk.pages + " trang");
        boolean av = bk.availableCopies > 0;
        Rows.add(b.bdRows, "Trạng thái", av ? "Còn " + bk.availableCopies + " bản tại thư viện" : "Tạm hết · đang được mượn",
                av ? R.color.sl_green_text : R.color.sl_red, false);
        b.bdDesc.setText(bk.description);
        renderWish(bk.id);
        b.bdAction.setOnClickListener(v -> {
            if (!WISH.remove(bk.id)) WISH.add(bk.id);
            renderWish(bk.id);
            toast(WISH.contains(bk.id) ? "Đã lưu vào danh sách muốn đọc" : "Đã bỏ khỏi danh sách muốn đọc");
        });
        b.bdNote.setText(av ? "Mang thẻ thư viện đến quầy thủ thư để mượn. Thời hạn mượn 14 ngày."
                : "Hiện chưa có bản sẵn sàng. Lưu sách để theo dõi khi có bản được trả.");
        if (first) {
            Ui.pop(b.bdCover, 0);
            Ui.slideIn(b.bdTitle, 100);
            Ui.slideIn(b.bdRows, 140);
            Ui.slideIn(b.bdAction, 180);
        }
    }

    private void renderWish(String id) {
        boolean on = WISH.contains(id);
        b.bdAction.setText(on ? "✓ Đã lưu muốn đọc" : "Lưu vào danh sách muốn đọc");
        b.bdAction.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                Ui.color(requireContext(), on ? R.color.sl_green : R.color.sl_white)));
        b.bdAction.setTextColor(Ui.color(requireContext(), on ? R.color.sl_white : R.color.sl_green_text));
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
