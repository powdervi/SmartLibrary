package com.smartlibrary.app.ui.admin.card;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.CardStatus;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.admin.WizardFragment;
import com.smartlibrary.app.ui.components.Dialogs;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.PinPadView;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.Wizard;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.CardViewModel;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gia hạn thẻ thư viện (Flow 9): chọn hạn sử dụng mới → thủ thư nhập PUK 8 chữ số → xác nhận.
 * Không dùng PIN của chủ thẻ. PUK chỉ nằm trong bàn phím cho tới khi gửi, không lưu, không ghi log.
 */
public class RenewFragment extends WizardFragment {
    private static final String[] STEPS = {"Chọn hạn mới", "Nhập PUK", "Hoàn tất"};

    /** Một lựa chọn hạn sử dụng mới. */
    private static final class Option {
        final String label;
        final long expiry;

        Option(String label, long expiry) { this.label = label; this.expiry = expiry; }
    }

    private CardViewModel vm;
    private SmartCard card;
    private final List<Option> options = new ArrayList<>();
    private int selected;
    private PinPadView pad;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        vm = new ViewModelProvider(this).get(CardViewModel.class);
        wz = new Wizard(b, "Gia hạn thẻ", STEPS, v -> { if (wz.step() == 1) step(0); else back(); });
        busyOverlay(vm, "Backend gửi lệnh gia hạn qua CardGateway…", "Không rút thẻ khỏi đầu đọc");
        vm.card.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            if (!r.isOk()) { error(r.message); return; }
            boolean first = card == null;
            card = r.data;
            if (first) { buildOptions(); step(0); }
        });
        vm.op().observe(getViewLifecycleOwner(), e -> {
            Result<LibraryTransaction> r = e.take();
            if (r == null) return;
            if (r.isOk() || Result.UNKNOWN_RESULT.equals(r.code)) {
                LinearLayout p = wz.show(2);
                done(p, r, "Đã gia hạn thẻ", "Hạn sử dụng mới: " + Fmt.date(r.data.dueAt)
                        + "\nPUK hợp lệ · bộ đếm PUK đặt lại 5/5. Hạn trả sách đang mượn giữ nguyên.");
                wz.closeIcon();
                wz.primary("Về chi tiết thẻ", true, v -> back());
            } else if (Result.WRONG_PUK.equals(r.code) || Result.INVALID.equals(r.code)) {
                if (pad == null) { error(r.message); return; }
                pad.showError(r.message);
                if (r.triesLeft >= 0) pukHint(r.triesLeft);
                wz.enablePrimary(false);
            } else if (Result.CARD_CANCELLED.equals(r.code)) {
                cancelled(r.message);
            } else error(r.message);
        });
        vm.get(arg("id"));
    }

    private static long endOfAugust(int year) {
        Calendar c = Calendar.getInstance();
        c.set(year, Calendar.AUGUST, 31, 23, 59, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private long plusYears(int y) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(Math.max(card.expiresAt, System.currentTimeMillis()));
        c.add(Calendar.YEAR, y);
        return c.getTimeInMillis();
    }

    /** +1 năm, +2 năm, và "Đến hết khóa học" (31/08 năm kết thúc khóa, ví dụ "K66 · 2021–2026"). */
    private void buildOptions() {
        options.clear();
        options.add(new Option("+1 năm", plusYears(1)));
        options.add(new Option("+2 năm", plusYears(2)));
        if (card.cohort != null) {
            Matcher m = Pattern.compile("(\\d{4})\\D+(\\d{4})").matcher(card.cohort);
            if (m.find()) options.add(new Option("Đến hết khóa học", endOfAugust(Integer.parseInt(m.group(2)))));
        }
        selected = 0;
    }

    private boolean valid() { return options.get(selected).expiry > card.expiresAt; }

    private void step(int i) {
        pad = null;
        LinearLayout p = wz.show(i);
        header(card);
        if (card.status != CardStatus.ACTIVE && card.status != CardStatus.EXPIRED) {
            Steps.note(p, "Thẻ ở trạng thái \"" + card.status.label + "\" không thể gia hạn.", Steps.Tone.RED);
            wz.primary("Đóng", true, v -> back());
            return;
        }
        TextView kind = Steps.note(p, "Gia hạn thẻ thư viện (hạn sử dụng của thẻ). Không phải gia hạn mượn sách: hạn trả các sách đang mượn không thay đổi.", Steps.Tone.BLUE);
        kind.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_badge, 0, 0, 0);
        if (i == 0) choose(p);
        else puk(p);
    }

    private void choose(LinearLayout p) {
        Option o = options.get(selected);
        boolean ok = valid();
        LinearLayout rows = Steps.infoCard(p, 12);
        Rows.add(rows, "Hạn hiện tại", Fmt.date(card.expiresAt), card.status == CardStatus.EXPIRED ? R.color.sl_amber : 0, false);
        Rows.add(rows, "Hạn mới", Fmt.date(o.expiry), ok ? R.color.sl_green_text : R.color.sl_red, false);
        Steps.section(p, "Chọn hạn sử dụng mới");
        for (int k = 0; k < options.size(); k++) {
            Option op = options.get(k);
            int idx = k;
            ItemEntityBinding e = Steps.entity(p);
            Entity.text(e, op.label, "đến " + Fmt.date(op.expiry), false);
            Entity.selectable(e, k == selected);
            e.getRoot().setOnClickListener(v -> { selected = idx; step(0); });
        }
        if (!ok) {
            TextView err = Steps.note(p, "Hạn mới phải sau hạn hiện tại (" + Fmt.date(card.expiresAt) + ").", Steps.Tone.RED);
            Ui.shake(err);
        }
        Steps.note(p, "Thủ thư nhập mã PUK 8 chữ số của thẻ ở bước tiếp theo. Không cần PIN của chủ thẻ. Số dư, nợ và lịch sử trên thẻ không thay đổi.", Steps.Tone.GRAY);
        wz.primary("Tiếp tục · nhập PUK", ok, v -> { if (valid()) step(1); });
    }

    private void pukHint(int left) {
        pad.setHint("Còn " + left + "/" + LibraryRules.MAX_PUK_TRIES + " lần thử PUK · sai 5 lần thẻ sẽ bị hủy");
    }

    private void puk(LinearLayout p) {
        Option o = options.get(selected);
        pad = Steps.pinPad(p, "Nhập mã PUK", "Gia hạn đến " + Fmt.date(o.expiry) + " · PUK 8 chữ số do thủ thư nhập", 8);
        pukHint(card.pukTriesLeft);
        pad.setMessage("PUK demo: 12345678");
        pad.setListener(n -> wz.enablePrimary(n == 8));
        Ui.slideIn(pad, 0);
        wz.primary("Gia hạn thẻ", false, v -> {
            String code = pad.value();
            if (!LibraryRules.isValidPuk(code)) { pad.showError("PUK gồm đúng 8 chữ số."); return; }
            Dialogs.confirm(requireContext(), R.drawable.ic_renew, false, "Gia hạn thẻ " + card.cardNo + "?",
                    "Hạn sử dụng thẻ đổi từ " + Fmt.date(card.expiresAt) + " thành " + Fmt.date(o.expiry)
                            + ". Hạn trả của các sách đang mượn không thay đổi.",
                    "Xác nhận gia hạn", null, x -> {
                        vm.renew(card.id, code, o.expiry);
                        pad.clear();
                    });
        });
    }

    /** Sai PUK 5 lần: thẻ bị hủy vĩnh viễn. */
    private void cancelled(String msg) {
        pad = null;
        LinearLayout p = wz.show(2);
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(0, Ui.dp(requireContext(), 30), 0, 0);
        ImageView ic = new ImageView(requireContext());
        ic.setImageResource(R.drawable.ic_card_off);
        ic.setImageTintList(ColorStateList.valueOf(Ui.color(requireContext(), R.color.sl_red)));
        ic.setBackgroundResource(R.drawable.bg_circle);
        Ui.tint(ic, Ui.color(requireContext(), R.color.sl_red_soft));
        int pd = Ui.dp(requireContext(), 18);
        ic.setPadding(pd, pd, pd, pd);
        box.addView(ic, new LinearLayout.LayoutParams(Ui.dp(requireContext(), 76), Ui.dp(requireContext(), 76)));
        TextView t = Steps.section(box, "Không thể gia hạn · thẻ đã bị hủy");
        t.setTextSize(19);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextColor(Ui.color(requireContext(), R.color.sl_red_dark));
        t.setGravity(Gravity.CENTER);
        Steps.caption(box, msg + " Cần phát hành thẻ mới cho bạn đọc.").setGravity(Gravity.CENTER);
        p.addView(box);
        Ui.shake(box);
        wz.closeIcon();
        wz.primary("Về chi tiết thẻ", true, v -> back());
        device().refresh();
    }
}
