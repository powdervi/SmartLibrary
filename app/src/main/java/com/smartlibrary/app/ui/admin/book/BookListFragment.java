package com.smartlibrary.app.ui.admin.book;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentListBinding;
import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.ListAdapterKit;
import com.smartlibrary.app.ui.components.ListScreen;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.viewmodel.BookViewModel;

/** Kho sách (catalog quản trị). */
public class BookListFragment extends BaseFragment {
    private FragmentListBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentListBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TopBar.setup(b.bar, true, "Kho sách", 0, v -> back());
        TopBar.action(b.bar, R.drawable.ic_add, "Thêm sách", v -> go(R.id.bookForm));
        BookViewModel vm = new ViewModelProvider(this).get(BookViewModel.class);
        ListAdapterKit<Book> adapter = new ListAdapterKit<Book>(x -> x.id, x -> x.title + x.author + x.availableCopies + "/" + x.totalCopies, (e, x) -> {
            Entity.cover(e, x.coverBg, x.coverFg, x.title);
            Entity.text(e, x.title, x.author + " · " + x.category, false);
            boolean av = x.availableCopies > 0;
            Entity.meta(e, av ? "Sẵn sàng " + x.availableCopies + "/" + x.totalCopies + " bản" : "Hết bản sao · " + x.totalCopies + " bản",
                    av ? R.color.sl_green_text : R.color.sl_red);
            e.entChevron.setVisibility(View.VISIBLE);
        }).onClick((x, e) -> go(R.id.adminBookDetail, args("id", x.id)));
        ListScreen<Book> ls = new ListScreen<>(b, adapter)
                .search("Tên sách, tác giả, ISBN")
                .chips(new String[][]{{"Tất cả", "Tất cả"}, {"Công nghệ", "Công nghệ"}, {"Văn học", "Văn học"}, {"Kinh tế", "Kinh tế"}, {"Khoa học", "Khoa học"}}, null)
                .fab("Thêm sách", v -> go(R.id.bookForm))
                .onQuery(vm::list);
        vm.books.observe(getViewLifecycleOwner(), r -> ls.render(r, R.drawable.ic_search_off, "Không có đầu sách phù hợp", "Thử từ khóa khác.",
                r != null && r.isOk() ? r.data.size() + " đầu sách" : null));
        observeData(ls::reload);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
