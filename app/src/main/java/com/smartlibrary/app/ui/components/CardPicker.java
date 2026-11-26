package com.smartlibrary.app.ui.components;

import android.content.Context;
import android.view.LayoutInflater;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.model.CardStatus;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.utils.Ui;

/** Sheet "Chọn thẻ ảo" — mô phỏng thao tác cắm thẻ vật lý vào đầu đọc. */
public final class CardPicker {
    public interface Pick { void onPick(SmartCard c); }

    private CardPicker() {}

    public static void show(Context ctx, String title, boolean includeBlank, Pick pick) {
        BottomSheetDialog d = new BottomSheetDialog(ctx);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(ctx, 18);
        root.setPadding(p, Ui.dp(ctx, 8), p, p);
        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextSize(17);
        t.setTextColor(Ui.color(ctx, R.color.sl_navy));
        t.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        root.addView(t);
        TextView s = new TextView(ctx);
        s.setText("Mô phỏng thao tác cắm thẻ vật lý vào đầu đọc");
        s.setTextSize(12);
        s.setTextColor(Ui.color(ctx, R.color.sl_text_muted));
        s.setPadding(0, Ui.dp(ctx, 2), 0, Ui.dp(ctx, 12));
        root.addView(s);
        android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        root.addView(sv);
        d.setContentView(root);
        RepositoryProvider.cards().list(null, "all", r -> {
            if (!r.isOk()) return;
            for (SmartCard c : r.data) {
                if (!includeBlank && c.status == CardStatus.UNISSUED) continue;
                ItemEntityBinding e = ItemEntityBinding.inflate(LayoutInflater.from(ctx), list, true);
                Entity.reset(e);
                e.entCardMini.setVisibility(android.view.View.VISIBLE);
                Entity.text(e, c.holderName == null ? "Thẻ trắng" : c.holderName, c.cardNo, true);
                e.entPill.setVisibility(android.view.View.VISIBLE);
                Pills.card(e.entPill, c.status);
                e.getRoot().setOnClickListener(v -> { d.dismiss(); pick.onPick(c); });
            }
        });
        d.show();
    }
}
