package com.smartlibrary.app.ui.components;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;

import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.chip.Chip;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentListBinding;
import com.smartlibrary.app.model.Result;

import java.util.List;

/** Cấu hình nhanh màn hình danh sách: thanh tìm kiếm, chip lọc, trạng thái, FAB. */
public class ListScreen<T> {
    public interface OnQuery { void run(String query, String filter); }

    private final FragmentListBinding b;
    private final StateView state;
    private final ListAdapterKit<T> adapter;
    private String filter;
    private OnQuery onQuery;
    /** >0: chờ người dùng ngừng gõ rồi mới tìm (giảm số request tới Backend). */
    private long debounceMs;
    private final Runnable debounced = this::reload;

    public ListScreen(FragmentListBinding b, ListAdapterKit<T> adapter) {
        this.b = b;
        this.adapter = adapter;
        b.listRecycler.setLayoutManager(new LinearLayoutManager(b.getRoot().getContext()));
        b.listRecycler.setAdapter(adapter);
        state = new StateView(b.listState, this::reload);
        state.loading();
    }

    public ListScreen<T> search(String hint) {
        b.listSearchBox.setVisibility(View.VISIBLE);
        b.listSearch.setHint(hint);
        b.listSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void afterTextChanged(Editable s) {
                if (debounceMs <= 0) { reload(); return; }
                b.listSearch.removeCallbacks(debounced);
                b.listSearch.postDelayed(debounced, debounceMs);
            }
        });
        return this;
    }

    /** filters: cặp {khóa, nhãn}. */
    public ListScreen<T> chips(String[][] filters, String initial) {
        b.listChipsScroll.setVisibility(View.VISIBLE);
        filter = initial == null ? filters[0][0] : initial;
        for (String[] f : filters) {
            Chip c = (Chip) LayoutInflater.from(b.getRoot().getContext()).inflate(R.layout.item_chip, b.listChips, false);
            c.setId(View.generateViewId());
            c.setText(f[1]);
            c.setChecked(f[0].equals(filter));
            c.setOnClickListener(v -> { filter = f[0]; reload(); });
            b.listChips.addView(c);
        }
        return this;
    }

    public ListScreen<T> fab(String label, View.OnClickListener l) {
        b.listFab.setVisibility(View.VISIBLE);
        b.listFab.setText(label);
        b.listFab.setOnClickListener(l);
        return this;
    }

    public ListScreen<T> onQuery(OnQuery q) { onQuery = q; return this; }

    public ListScreen<T> debounce(long ms) { debounceMs = ms; return this; }

    /** Gọi khi cuộn gần cuối danh sách (phân trang phía Backend). */
    public ListScreen<T> onEndReached(Runnable r) {
        b.listRecycler.addOnScrollListener(new androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@androidx.annotation.NonNull androidx.recyclerview.widget.RecyclerView rv, int dx, int dy) {
                if (dy <= 0) return;
                LinearLayoutManager lm = (LinearLayoutManager) rv.getLayoutManager();
                if (lm != null && lm.findLastVisibleItemPosition() >= adapter.getItemCount() - 3) r.run();
            }
        });
        return this;
    }

    public void caption(String text) {
        b.listCaption.setVisibility(text == null ? View.GONE : View.VISIBLE);
        b.listCaption.setText(text);
    }

    public String query() { return b.listSearch.getText() == null ? null : b.listSearch.getText().toString(); }

    public String filter() { return filter; }

    public void reload() { if (onQuery != null) onQuery.run(query(), filter); }

    public void render(Result<List<T>> r, int emptyIcon, String emptyTitle, String emptyMsg, String caption) {
        if (r == null) return;
        if (!r.isOk()) { state.error(r.message); return; }
        boolean first = adapter.getItemCount() == 0;
        adapter.submitList(r.data);
        if (caption != null) { b.listCaption.setVisibility(View.VISIBLE); b.listCaption.setText(caption); }
        if (r.data.isEmpty()) state.empty(emptyIcon, emptyTitle, emptyMsg, null);
        else {
            state.content();
            if (first) b.listRecycler.scheduleLayoutAnimation();
        }
    }
}
