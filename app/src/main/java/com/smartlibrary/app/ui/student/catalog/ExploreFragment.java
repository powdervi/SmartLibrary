package com.smartlibrary.app.ui.student.catalog;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.FragmentNavigator;
import androidx.recyclerview.widget.GridLayoutManager;

import com.google.android.material.chip.Chip;
import com.google.android.material.transition.MaterialElevationScale;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentExploreBinding;
import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.BookTileAdapter;
import com.smartlibrary.app.ui.components.StateView;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.StudentViewModel;

/** Khám phá & tìm kiếm sách (lọc theo thể loại, skeleton khi tải, trạng thái rỗng/lỗi). */
public class ExploreFragment extends BaseFragment {
    private static final String[] CHIPS = {"Tất cả", "Công nghệ", "Văn học", "Kinh tế", "Khoa học"};
    private FragmentExploreBinding b;
    private StudentViewModel vm;
    private BookTileAdapter adapter;
    private StateView state;
    private String cat = "Tất cả";
    private ObjectAnimator shimmer;

    @Override protected boolean topLevel() { return true; }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentExploreBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        postponeEnterTransition();
        view.post(this::startPostponedEnterTransition);
        vm = new ViewModelProvider(this).get(StudentViewModel.class);
        if (arg("cat") != null) cat = arg("cat");
        adapter = new BookTileAdapter(true, this::open);
        b.exList.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        b.exList.setAdapter(adapter);
        state = new StateView(b.exState, this::reset);
        for (String c : CHIPS) {
            Chip chip = (Chip) getLayoutInflater().inflate(R.layout.item_chip, b.exChips, false);
            chip.setText(c);
            chip.setId(View.generateViewId());
            chip.setChecked(c.equals(cat));
            chip.setOnClickListener(v -> { cat = c; load(); });
            b.exChips.addView(chip);
        }
        b.exSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence x, int a, int c, int d) { Ui.show(b.exClear, x.length() > 0); }
            @Override public void afterTextChanged(Editable e) { load(); }
        });
        b.exClear.setOnClickListener(v -> b.exSearch.setText(""));
        vm.books.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            skeleton(false);
            if (!r.isOk()) { state.error(r.message); return; }
            b.exCount.setText("Sách (" + r.data.size() + ")");
            adapter.submitList(r.data);
            if (r.data.isEmpty()) {
                Ui.show(b.exList, false);
                state.empty(R.drawable.ic_search_off, "Không tìm thấy sách phù hợp", "Thử từ khóa khác hoặc bỏ bớt bộ lọc thể loại.", "Xóa bộ lọc");
            } else {
                state.content();
                if (b.exList.getVisibility() != View.VISIBLE) { Ui.show(b.exList, true); b.exList.scheduleLayoutAnimation(); }
            }
        });
        observeData(this::load);
    }

    private void reset() {
        cat = "Tất cả";
        for (int i = 0; i < b.exChips.getChildCount(); i++) ((Chip) b.exChips.getChildAt(i)).setChecked(i == 0);
        b.exSearch.setText("");
        load();
    }

    private void load() {
        if (adapter.getItemCount() == 0) skeleton(true);
        String q = b.exSearch.getText() == null ? null : b.exSearch.getText().toString();
        vm.books(q, cat);
    }

    /** Skeleton "shim" khi tải lần đầu. */
    private void skeleton(boolean on) {
        Ui.show(b.exSkeleton, on);
        if (on && shimmer == null) {
            shimmer = ObjectAnimator.ofFloat(b.exSkeleton, View.ALPHA, 1f, 0.45f);
            shimmer.setDuration(700);
            shimmer.setRepeatMode(ValueAnimator.REVERSE);
            shimmer.setRepeatCount(ValueAnimator.INFINITE);
            shimmer.start();
        } else if (!on && shimmer != null) {
            shimmer.cancel();
            shimmer = null;
        }
    }

    /** Book detail transition: Material Container Transform từ ảnh bìa. */
    private void open(Book bk, View cover) {
        setExitTransition(new MaterialElevationScale(false));
        setReenterTransition(new MaterialElevationScale(true));
        FragmentNavigator.Extras extras = new FragmentNavigator.Extras.Builder().addSharedElement(cover, "cover_" + bk.id).build();
        nav().navigate(R.id.bookDetail, args("id", bk.id), null, extras);
    }

    @Override
    public void onDestroyView() {
        if (shimmer != null) shimmer.cancel();
        shimmer = null;
        super.onDestroyView();
        b = null;
    }
}
