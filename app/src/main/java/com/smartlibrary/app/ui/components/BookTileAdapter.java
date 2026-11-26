package com.smartlibrary.app.ui.components;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ItemBookTileBinding;
import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.utils.Ui;

/** Ô bìa sách (danh mục Khám phá / Mới cập nhật). */
public class BookTileAdapter extends ListAdapter<Book, BookTileAdapter.VH> {
    public interface Click { void onBook(Book b, View cover); }

    private final boolean grid;
    private final Click click;

    public BookTileAdapter(boolean grid, Click click) {
        super(new DiffUtil.ItemCallback<Book>() {
            @Override public boolean areItemsTheSame(@NonNull Book a, @NonNull Book b) { return a.id.equals(b.id); }

            @Override
            public boolean areContentsTheSame(@NonNull Book a, @NonNull Book b) {
                return a.title.equals(b.title) && a.availableCopies == b.availableCopies && a.totalCopies == b.totalCopies;
            }
        });
        this.grid = grid;
        this.click = click;
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemBookTileBinding b;

        VH(ItemBookTileBinding b) { super(b.getRoot()); this.b = b; }
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup p, int t) {
        ItemBookTileBinding b = ItemBookTileBinding.inflate(LayoutInflater.from(p.getContext()), p, false);
        if (grid) {
            ViewGroup.LayoutParams lp = b.getRoot().getLayoutParams();
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            b.getRoot().setLayoutParams(lp);
            ViewGroup.LayoutParams cl = b.tileCover.getLayoutParams();
            cl.width = ViewGroup.LayoutParams.MATCH_PARENT;
            cl.height = Ui.dp(p.getContext(), 200);
            b.tileCover.setLayoutParams(cl);
        }
        return new VH(b);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        Book b = getItem(pos);
        h.b.tileCover.setBook(b.coverBg, b.coverFg, b.title, b.author);
        ViewCompat.setTransitionName(h.b.tileCover, "cover_" + b.id);
        h.b.tileTitle.setText(b.title);
        if (grid) {
            boolean av = b.availableCopies > 0;
            h.b.tileSub.setText(av ? "Còn " + b.availableCopies + "/" + b.totalCopies + " bản" : "Hết bản sao");
            h.b.tileSub.setTextColor(Ui.color(h.itemView.getContext(), av ? R.color.sl_green_text : R.color.sl_red));
        } else {
            h.b.tileSub.setText(b.author);
        }
        h.itemView.setOnClickListener(v -> click.onBook(b, h.b.tileCover));
    }
}
