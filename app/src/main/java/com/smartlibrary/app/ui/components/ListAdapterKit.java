package com.smartlibrary.app.ui.components;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.smartlibrary.app.databinding.ItemEntityBinding;

import java.util.Objects;

/**
 * ListAdapter + DiffUtil dùng chung cho mọi danh sách dạng hàng (item_entity.xml).
 * Mỗi màn hình chỉ cần cung cấp cách gắn dữ liệu và khóa so sánh.
 */
public class ListAdapterKit<T> extends ListAdapter<T, ListAdapterKit.VH> {
    public interface Binder<T> { void bind(ItemEntityBinding b, T item); }

    public interface Key<T> { Object of(T item); }

    public interface Click<T> { void onClick(T item, ItemEntityBinding b); }

    private final Binder<T> binder;
    private Click<T> click;

    public ListAdapterKit(Key<T> id, Key<T> content, Binder<T> binder) {
        super(new DiffUtil.ItemCallback<T>() {
            @Override public boolean areItemsTheSame(@NonNull T a, @NonNull T b) { return Objects.equals(id.of(a), id.of(b)); }

            @Override public boolean areContentsTheSame(@NonNull T a, @NonNull T b) { return Objects.equals(content.of(a), content.of(b)); }
        });
        this.binder = binder;
    }

    public ListAdapterKit<T> onClick(Click<T> c) { click = c; return this; }

    static class VH extends RecyclerView.ViewHolder {
        final ItemEntityBinding b;

        VH(ItemEntityBinding b) { super(b.getRoot()); this.b = b; }
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(ItemEntityBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        T item = getItem(position);
        Entity.reset(h.b);
        binder.bind(h.b, item);
        h.b.getRoot().setOnClickListener(click == null ? null : v -> click.onClick(item, h.b));
        h.b.getRoot().setClickable(click != null);
    }
}
