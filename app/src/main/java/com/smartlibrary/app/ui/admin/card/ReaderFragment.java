package com.smartlibrary.app.ui.admin.card;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentReaderBinding;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.model.CardStatus;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.CardPicker;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.Pills;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.ReaderDeviceViewModel;
import com.smartlibrary.app.viewmodel.ReaderDeviceViewModel.State;

/**
 * Đầu đọc thẻ ảo (Flow 1). Hoạt ảnh cắm/rút bằng MotionLayout, đèn LED nhấp nháy khi kết nối.
 * Kết nối thực chất là yêu cầu Backend đọc thẻ — không có APDU trong ứng dụng.
 */
public class ReaderFragment extends BaseFragment {
    private FragmentReaderBinding b;
    private ReaderDeviceViewModel dev;
    private ObjectAnimator blink, pulse;
    private State last;

    @Override protected boolean topLevel() { return true; }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentReaderBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TopBar.setup(b.bar, true, "Đầu đọc thẻ ảo", 0, null);
        TopBar.meta(b.bar, "READER-01");
        dev = device();
        last = null;
        dev.state().observe(getViewLifecycleOwner(), this::render);
        dev.card().observe(getViewLifecycleOwner(), c -> { if (dev.state().getValue() == State.CONNECTED) render(State.CONNECTED); });
        observeData(dev::refresh);
    }

    private void moveCard(State st, boolean animate) {
        int target;
        switch (st) {
            case PLACING: target = R.id.card_placed; break;
            case INSERTING: case CONNECTING: case CONNECTED: case ERROR: target = R.id.card_inserted; break;
            default: target = R.id.card_hidden;
        }
        if (animate) b.rdMotion.transitionToState(target);
        else b.rdMotion.post(() -> { if (b != null) b.rdMotion.jumpToState(target); });
    }

    private void render(State st) {
        boolean animate = last != null;
        if (st != last) moveCard(st, animate);
        last = st;
        SmartCard c = dev.card().getValue();
        if (c != null) {
            b.rdCard.rcName.setText(c.holderName == null ? "Thẻ trắng" : c.holderName);
            b.rdCard.rcCid.setText(c.cardNo);
        }
        int led;
        String screen, sub;
        switch (st) {
            case PLACING: case INSERTING: led = R.color.sl_led_wait; screen = "INSERTING"; sub = "Đang cắm thẻ…"; break;
            case CONNECTING: led = R.color.sl_led_wait; screen = "CONNECTING"; sub = "Backend → CardGateway"; break;
            case CONNECTED: led = R.color.sl_led_ok; screen = "CONNECTED"; sub = c == null ? "" : c.cardNo; break;
            case ERROR: led = R.color.sl_led_err; screen = "NO RESPONSE"; sub = "Thẻ không phản hồi"; break;
            case REMOVING: led = R.color.sl_led_wait; screen = "EJECTING"; sub = "Đang rút thẻ…"; break;
            default: led = R.color.sl_led_off; screen = "NO CARD"; sub = "Chờ thẻ";
        }
        int ledColor = Ui.color(requireContext(), led);
        Ui.tint(b.rdLed, ledColor);
        Ui.tint(b.rdPulse, ledColor);
        b.rdScreen.setText(screen);
        b.rdScreen.setTextColor(ledColor);
        b.rdScreenSub.setText(sub);
        boolean busy = st == State.PLACING || st == State.INSERTING || st == State.CONNECTING || st == State.REMOVING;
        connecting(busy);
        panel(st, c);
    }

    /** Connecting indicator: LED nhấp nháy + vòng sóng lan toả. */
    private void connecting(boolean on) {
        if (on && blink == null) {
            blink = ObjectAnimator.ofFloat(b.rdLed, View.ALPHA, 1f, 0.25f);
            blink.setDuration(500); blink.setRepeatMode(ValueAnimator.REVERSE); blink.setRepeatCount(ValueAnimator.INFINITE);
            blink.start();
            pulse = ObjectAnimator.ofPropertyValuesHolder(b.rdPulse,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 0.5f, 1.5f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.5f, 1.5f),
                    PropertyValuesHolder.ofFloat(View.ALPHA, 0.8f, 0f));
            pulse.setDuration(1200); pulse.setRepeatCount(ValueAnimator.INFINITE);
            pulse.start();
        } else if (!on && blink != null) {
            blink.cancel(); pulse.cancel(); blink = null; pulse = null;
            b.rdLed.setAlpha(1f); b.rdPulse.setAlpha(0f);
        }
    }

    private MaterialButton button(ViewGroup parent, String text, boolean primary, float weight, View.OnClickListener l) {
        MaterialButton btn = (MaterialButton) getLayoutInflater().inflate(primary ? R.layout.btn_admin : R.layout.btn_outline, parent, false);
        btn.setText(text);
        btn.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
        if (parent.getChildCount() > 0) lp.setMarginStart(Ui.dp(requireContext(), 10));
        parent.addView(btn, lp);
        return btn;
    }

    private LinearLayout row(LinearLayout p) {
        LinearLayout r = new LinearLayout(requireContext());
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(requireContext(), 12);
        p.addView(r, lp);
        return r;
    }

    private TextView center(LinearLayout p, String text, float size, int color, boolean medium) {
        TextView t = new TextView(requireContext());
        t.setText(text);
        t.setTextSize(size);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(Ui.color(requireContext(), color));
        if (medium) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        p.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    private void pick() {
        CardPicker.show(requireContext(), "Chọn thẻ ảo", true, dev::insert);
    }

    private void panel(State st, SmartCard c) {
        LinearLayout p = b.rdPanel;
        p.removeAllViews();
        switch (st) {
            case EMPTY:
            case REMOVED: {
                boolean removed = st == State.REMOVED;
                center(p, removed ? "Đã rút thẻ an toàn" : "Chưa có thẻ trong đầu đọc", 18, R.color.sl_navy, true);
                center(p, removed ? "Phiên làm việc với thẻ đã kết thúc." : "Chọn một thẻ ảo để mô phỏng thao tác cắm thẻ vật lý. Backend sẽ đọc hồ sơ thẻ qua CardGateway.", 13, R.color.sl_text_muted, false);
                MaterialButton btn = button(row(p), removed ? "Chọn thẻ khác" : "Chọn thẻ ảo để cắm", true, 1, v -> pick());
                btn.setIconResource(R.drawable.ic_card);
                Ui.slideIn(p, 0);
                break;
            }
            case PLACING: case INSERTING: case CONNECTING: case REMOVING: {
                LinearLayout box = new LinearLayout(requireContext());
                box.setOrientation(LinearLayout.VERTICAL);
                box.setGravity(Gravity.CENTER_HORIZONTAL);
                CircularProgressIndicator spin = new CircularProgressIndicator(requireContext());
                spin.setIndeterminate(true);
                spin.setIndicatorColor(Ui.color(requireContext(), R.color.sl_admin));
                spin.setTrackColor(Ui.color(requireContext(), R.color.sl_key_pressed));
                box.addView(spin);
                p.addView(box);
                center(p, st == State.REMOVING ? "Đang rút thẻ…" : (st == State.CONNECTING ? "Đang kết nối thẻ…" : "Đang cắm thẻ…"), 15, R.color.sl_navy, true);
                center(p, "Yêu cầu REST → Backend → CardGateway · đọc hồ sơ thẻ", 12, R.color.sl_text_muted, false);
                Ui.fadeIn(p);
                break;
            }
            case ERROR: {
                TextView err = Steps.note(p, "Không thể kết nối thẻ\n" + dev.error().getValue(), Steps.Tone.RED);
                Ui.shake(err);
                LinearLayout r = row(p);
                button(r, "Rút thẻ", false, 1, v -> dev.eject());
                button(r, "Thử lại", true, 1, v -> dev.retry());
                break;
            }
            case CONNECTED: {
                if (c == null) return;
                LinearLayout card = Steps.infoCard(p, 0);
                ItemEntityBinding e = Steps.entity(card);
                e.getRoot().setElevation(0);
                Entity.avatar(e, c.initials(), false);
                Entity.text(e, c.holderName == null ? "Thẻ trắng — chưa phát hành" : c.holderName,
                        c.cardNo + (c.studentCode == null ? "" : " · " + c.studentCode), true);
                e.entPill.setVisibility(View.VISIBLE);
                Pills.card(e.entPill, c.status);
                LinearLayout cols = new LinearLayout(requireContext());
                cols.setPadding(Ui.dp(requireContext(), 8), Ui.dp(requireContext(), 12), Ui.dp(requireContext(), 8), Ui.dp(requireContext(), 12));
                card.addView(cols);
                col(cols, "PIN", c.status == CardStatus.PIN_BLOCKED ? "Khóa" : c.pinTriesLeft + "/3", c.pinTriesLeft < 3 ? R.color.sl_red : R.color.sl_green_text);
                col(cols, "Đang mượn", c.borrowedCopies.size() + "/5", R.color.sl_navy);
                col(cols, "Nợ phạt", Fmt.money(c.debt), c.debt > 50_000 ? R.color.sl_red : R.color.sl_navy);
                LinearLayout more = Steps.infoCard(p, 10);
                Rows.add(more, "Số dư", Fmt.money(c.balance));
                Rows.mono(more, "Bộ đếm (thẻ / nhật ký)", Fmt.counter(c.counter) + " / " + Fmt.counter(c.journalCounter));
                Rows.add(more, "Phản hồi Backend", "200 OK · mô phỏng", R.color.sl_green_text, false);
                if (c.hasMismatch()) Steps.note(p, "Bộ đếm trên thẻ khác nhật ký — kiểm tra tại Trung tâm đối soát.", Steps.Tone.AMBER).setOnClickListener(v -> go(R.id.recon));
                Ui.slideIn(card, 0);
                if (c.status == CardStatus.UNISSUED) {
                    LinearLayout r = row(p);
                    button(r, "Rút thẻ", false, 1, v -> dev.eject());
                    button(r, "Phát hành thẻ này", true, 1.3f, v -> go(R.id.issueCard, args("card", c.id)));
                    break;
                }
                LinearLayout r1 = row(p);
                button(r1, "Ngắt kết nối", false, 1, v -> dev.eject());
                button(r1, "Mượn sách", true, 1.3f, v -> go(R.id.borrow, args("card", c.id)));
                LinearLayout r2 = row(p);
                button(r2, "Trả sách", false, 1, v -> go(R.id.returnBook, args("card", c.id)));
                button(r2, "Nạp / Phạt", false, 1, v -> go(R.id.finance, args("card", c.id)));
                button(r2, "Chi tiết", false, 1, v -> go(R.id.cardDetail, args("id", c.id)));
                break;
            }
        }
    }

    private void col(LinearLayout parent, String label, String value, int color) {
        LinearLayout c = new LinearLayout(requireContext());
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView l = new TextView(requireContext());
        l.setText(label); l.setTextSize(11); l.setTextColor(Ui.color(requireContext(), R.color.sl_text_muted));
        TextView v = new TextView(requireContext());
        v.setText(value); v.setTextSize(15); v.setTextColor(Ui.color(requireContext(), color));
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        c.addView(l); c.addView(v);
        parent.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    }

    @Override
    public void onDestroyView() {
        connecting(false);
        super.onDestroyView();
        b = null;
    }
}
