package com.smartlibrary.app.ui.admin.card;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import java.util.List;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.smartlibrary.app.viewmodel.CardPinGate;
import com.smartlibrary.app.ui.components.SecureScreen;
import com.smartlibrary.app.ui.components.PinPadView;
import com.smartlibrary.app.model.ProtectedProfile;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentReaderBinding;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.BookCopy;
import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.VirtualReader;
import com.smartlibrary.app.model.CardProtectedData;
import com.smartlibrary.app.model.CardStatus;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.CardPicker;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.PinSheet;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.CardSessionLifecycle;
import com.smartlibrary.app.viewmodel.ReaderDeviceViewModel;
import com.smartlibrary.app.viewmodel.ReaderDeviceViewModel.State;

/**
 * Đầu đọc thẻ ảo (Flow 1). Hoạt ảnh cắm/rút bằng MotionLayout, đèn LED nhấp nháy khi kết nối.
 * Kết nối thực chất là yêu cầu Backend đọc thẻ — không có APDU trong ứng dụng.
 * Sau khi cắm chỉ hiện GET_STATUS + tra cứu MySQL; dữ liệu bảo vệ trên chip cần chủ thẻ xác thực PIN.
 * Remote (M1): Card Session thật — chọn Virtual Reader, Insert = POST /card-sessions, Eject = DELETE.
 */
public class ReaderFragment extends BaseFragment {
    private FragmentReaderBinding b;
    private ReaderDeviceViewModel dev;
    private ObjectAnimator blink, pulse;
    private State last;
    /** Lần đọc dữ liệu bảo vệ đã hiển thị (chỉ chạy hiệu ứng mở một lần cho mỗi lần đọc). */
    private long revealed;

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
        dev = device();
        TopBar.meta(b.bar, dev.isRemote() ? "CARD SESSION" : "READER-01");
        // E2E-03: footer "Chế độ Demo" chỉ ở Demo; Remote đang gọi Backend thật.
        b.readerDemoNote.setVisibility(dev.isRemote() ? View.GONE : View.VISIBLE);
        last = null;
        revealed = 0;
        dev.state().observe(getViewLifecycleOwner(), this::render);
        dev.card().observe(getViewLifecycleOwner(), c -> rerenderConnected());
        dev.secured().observe(getViewLifecycleOwner(), d -> rerenderConnected());
        dev.reading().observe(getViewLifecycleOwner(), r -> rerenderConnected());
        dev.readError().observe(getViewLifecycleOwner(), e -> { String m = e.take(); if (m != null) error(m); });
        if (dev.isRemote()) {
            dev.remoteSession().observe(getViewLifecycleOwner(), l -> rerenderConnected());
            dev.pinGate().observe(getViewLifecycleOwner(), g -> rerenderConnected());
            dev.readers().observe(getViewLifecycleOwner(), l -> rerenderIdle());
            dev.readersLoading().observe(getViewLifecycleOwner(), l -> rerenderIdle());
            dev.readersError().observe(getViewLifecycleOwner(), l -> rerenderIdle());
            State st = dev.state().getValue();
            if (st == State.EMPTY || st == State.REMOVED) dev.loadReaders();
        } else {
            observeData(dev::refresh);
        }
    }

    private void rerenderIdle() {
        State st = dev.state().getValue();
        if (st == State.EMPTY || st == State.REMOVED) render(st);
    }

    @Nullable
    private CardSession remoteSession() {
        CardSessionLifecycle l = dev.remoteSession().getValue();
        return l == null ? null : l.session();
    }

    private void rerenderConnected() { if (dev.state().getValue() == State.CONNECTED) render(State.CONNECTED); }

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
        if (st != State.CONNECTED) secure(false); // hồ sơ bảo vệ đã bị xoá khi rời CONNECTED
        if (st != last) moveCard(st, animate);
        last = st;
        SmartCard c = dev.card().getValue();
        CardSession rs = dev.isRemote() ? remoteSession() : null;
        if (rs != null) {
            b.rdCard.rcName.setText(rs.status.isBlank() ? "Thẻ trắng" : "Thẻ · " + rs.status.appletState);
            b.rdCard.rcCid.setText(rs.status.cardUid);
        } else if (c != null) {
            b.rdCard.rcName.setText(c.holderName == null ? "Thẻ trắng" : c.holderName);
            b.rdCard.rcCid.setText(c.cardNo);
        }
        int led;
        String screen, sub;
        switch (st) {
            case PLACING: case INSERTING: led = R.color.sl_led_wait; screen = "INSERTING"; sub = "Đang cắm thẻ…"; break;
            case CONNECTING: led = R.color.sl_led_wait; screen = "CONNECTING"; sub = "Backend → CardGateway"; break;
            case CONNECTED: led = R.color.sl_led_ok; screen = "CONNECTED"; sub = rs != null ? rs.status.cardUid : c == null ? "" : c.cardNo; break;
            case ERROR: led = R.color.sl_led_err; screen = dev.isRemote() ? "ERROR" : "NO RESPONSE"; sub = dev.isRemote() ? remoteErrorCode() : "Thẻ không phản hồi"; break;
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
        boolean busy = st == State.PLACING || st == State.INSERTING || st == State.CONNECTING || st == State.REMOVING;
        if (dev.isRemote() && !busy) {
            remotePanel(p, st);
            return;
        }
        switch (st) {
            case EMPTY:
            case REMOVED: {
                boolean removed = st == State.REMOVED;
                center(p, removed ? "Đã rút thẻ an toàn" : "Chưa có thẻ trong đầu đọc", 18, R.color.sl_navy, true);
                center(p, removed ? "Phiên làm việc với thẻ đã kết thúc." : "Chọn một thẻ ảo để mô phỏng thao tác cắm thẻ vật lý. Backend sẽ đọc trạng thái thẻ qua CardGateway.", 13, R.color.sl_text_muted, false);
                MaterialButton btn = button(row(p), removed ? "Chọn thẻ khác" : "Chọn thẻ ảo để cắm", true, 1, v -> pick());
                btn.setIconResource(R.drawable.ic_card);
                Ui.slideIn(p, 0);
                break;
            }
            case PLACING: case INSERTING: case CONNECTING: case REMOVING: {
                LinearLayout box = new LinearLayout(requireContext());
                box.setOrientation(LinearLayout.VERTICAL);
                box.setGravity(Gravity.CENTER_HORIZONTAL);
                box.addView(spinner());
                p.addView(box);
                center(p, st == State.REMOVING ? "Đang rút thẻ…" : (st == State.CONNECTING ? "Đang kết nối với thẻ…" : "Đang nhận thẻ…"), 15, R.color.sl_navy, true);
                center(p, st == State.REMOVING ? "Kết thúc phiên với thẻ" : "Backend → CardGateway · SELECT AID, GET_STATUS", 12, R.color.sl_text_muted, false);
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
                status(p, c);
                if (c.status == CardStatus.UNISSUED) {
                    arch(p);
                    LinearLayout r = row(p);
                    button(r, "Rút thẻ", false, 1, v -> dev.eject());
                    button(r, "Phát hành thẻ này", true, 1.3f, v -> go(R.id.issueCard, args("card", c.id)));
                    break;
                }
                CardProtectedData d = dev.secured().getValue();
                if (d == null || !c.id.equals(d.card.id)) { revealed = 0; locked(p, c); }
                else secured(p, d);
                arch(p);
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

    private CircularProgressIndicator spinner() {
        CircularProgressIndicator spin = new CircularProgressIndicator(requireContext());
        spin.setIndeterminate(true);
        spin.setIndicatorColor(Ui.color(requireContext(), R.color.sl_admin));
        spin.setTrackColor(Ui.color(requireContext(), R.color.sl_key_pressed));
        return spin;
    }

    // ---------- GET_STATUS (chip) + tra cứu Backend (MySQL) ----------

    /** Thanh tiêu đề nhỏ phân biệt nguồn dữ liệu: chip hay MySQL. */
    private void source(LinearLayout parent, int icon, String text, int bg, int fg) {
        TextView t = new TextView(requireContext());
        t.setText(text);
        t.setTextSize(10);
        t.setLetterSpacing(0.06f);
        t.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        t.setTextColor(Ui.color(requireContext(), fg));
        t.setBackgroundColor(Ui.color(requireContext(), bg));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        t.setCompoundDrawablePadding(Ui.dp(requireContext(), 8));
        t.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.color(requireContext(), fg)));
        int h = Ui.dp(requireContext(), 16), v = Ui.dp(requireContext(), 8);
        t.setPadding(h, v, h, v);
        parent.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private LinearLayout grid(LinearLayout parent, int bottomDp) {
        LinearLayout g = new LinearLayout(requireContext());
        g.setOrientation(LinearLayout.VERTICAL);
        int h = Ui.dp(requireContext(), 16);
        g.setPadding(h, Ui.dp(requireContext(), 12), h, Ui.dp(requireContext(), bottomDp));
        parent.addView(g);
        return g;
    }

    /** Một hàng hai ô trong lưới 2 cột. */
    private LinearLayout pair(LinearLayout grid) {
        LinearLayout r = new LinearLayout(requireContext());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (grid.getChildCount() > 0) lp.topMargin = Ui.dp(requireContext(), 10);
        grid.addView(r, lp);
        return r;
    }

    private void cell(LinearLayout row, String label, String value, int color, float size, boolean mono) {
        LinearLayout c = new LinearLayout(requireContext());
        c.setOrientation(LinearLayout.VERTICAL);
        TextView l = new TextView(requireContext());
        l.setText(label); l.setTextSize(11); l.setTextColor(Ui.color(requireContext(), R.color.sl_text_muted));
        TextView v = new TextView(requireContext());
        v.setText(value); v.setTextSize(size); v.setTextColor(Ui.color(requireContext(), color));
        v.setTypeface(mono ? Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) : Typeface.create("sans-serif-medium", Typeface.NORMAL));
        v.setPadding(0, Ui.dp(requireContext(), 2), 0, 0);
        c.addView(l); c.addView(v);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        if (row.getChildCount() > 0) lp.setMarginStart(Ui.dp(requireContext(), 14));
        row.addView(c, lp);
    }

    private static boolean expiringSoon(SmartCard c) {
        return c.expiresAt - System.currentTimeMillis() < 30 * LibraryRules.DAY;
    }

    /** Vòng đời thẻ theo GET_STATUS của applet. */
    private static String lifecycle(SmartCard c) {
        switch (c.status) {
            case ACTIVE: return expiringSoon(c) ? "ACTIVE · sắp hết hạn" : "ACTIVE";
            case PIN_BLOCKED: return "PIN_BLOCKED";
            case EXPIRED: return "EXPIRED";
            case UNISSUED: return "UNISSUED";
            default: return "TERMINATED";
        }
    }

    private static int lifecycleColor(SmartCard c) {
        switch (c.status) {
            case ACTIVE: return expiringSoon(c) ? R.color.sl_amber : R.color.sl_green_text;
            case PIN_BLOCKED: return R.color.sl_red;
            case EXPIRED: return R.color.sl_amber;
            default: return R.color.sl_text_muted;
        }
    }

    private static boolean pinBlocked(SmartCard c) { return c.status == CardStatus.PIN_BLOCKED || c.pinTriesLeft <= 0; }

    private void status(LinearLayout p, SmartCard c) {
        LinearLayout card = Steps.infoCard(p, 0);
        card.setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
        source(card, R.drawable.ic_memory, "JAVA CARD · GET_STATUS", R.color.sl_bg_note, R.color.sl_admin);
        LinearLayout g = grid(card, 14);
        LinearLayout r1 = pair(g);
        cell(r1, "CardID", c.cardNo, R.color.sl_navy, 14, true);
        cell(r1, "Vòng đời thẻ", lifecycle(c), lifecycleColor(c), 12, true);
        LinearLayout r2 = pair(g);
        boolean blocked = pinBlocked(c);
        cell(r2, "Lần thử PIN còn lại", blocked ? "Đã khóa" : c.pinTriesLeft + "/" + LibraryRules.MAX_PIN_TRIES,
                blocked ? R.color.sl_red : c.pinTriesLeft < LibraryRules.MAX_PIN_TRIES ? R.color.sl_amber : R.color.sl_navy, 15, false);
        cell(r2, "Lần thử PUK còn lại", c.pukTriesLeft + "/" + LibraryRules.MAX_PUK_TRIES,
                c.pukTriesLeft <= 2 ? R.color.sl_red : R.color.sl_navy, 15, false);

        source(card, R.drawable.ic_database, "BACKEND · MYSQL (tra theo CardID)", R.color.sl_bg_note, R.color.sl_blue);
        ItemEntityBinding e = Steps.entity(card);
        e.getRoot().setElevation(0);
        e.getRoot().setBackground(null);
        Entity.avatar(e, c.initials(), false);
        Entity.text(e, c.holderName == null ? "Thẻ trắng — chưa phát hành" : c.holderName,
                c.studentCode == null ? "Chưa gán bạn đọc" : "MSSV " + c.studentCode, true);
        Ui.slideIn(card, 0);
    }

    /** Trước khi xác thực PIN: không hiển thị dữ liệu bảo vệ như thể đã đọc từ applet. */
    private void locked(LinearLayout p, SmartCard c) {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackgroundResource(R.drawable.bg_dashed_box);
        int pad = Ui.dp(requireContext(), 14);
        box.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(requireContext(), 12);
        p.addView(box, lp);

        ImageView ic = new ImageView(requireContext());
        ic.setImageResource(R.drawable.ic_lock);
        ic.setImageTintList(ColorStateList.valueOf(Ui.color(requireContext(), R.color.sl_admin)));
        box.addView(ic, new LinearLayout.LayoutParams(Ui.dp(requireContext(), 28), Ui.dp(requireContext(), 28)));
        TextView t = center(box, "Sách đang mượn, số dư, nợ và hồ sơ mã hóa trên thẻ chỉ được đọc sau khi chủ thẻ xác thực PIN.", 12, R.color.sl_text_body, false);
        t.setPadding(0, Ui.dp(requireContext(), 8), 0, Ui.dp(requireContext(), 10));
        t.setLineSpacing(0, 1.3f);

        if (Boolean.TRUE.equals(dev.reading().getValue())) {
            box.addView(spinner());
            center(box, "CardGateway đang đọc dữ liệu bảo vệ…", 13, R.color.sl_navy, true).setPadding(0, Ui.dp(requireContext(), 8), 0, 0);
            return;
        }
        boolean blocked = pinBlocked(c);
        boolean usable = c.status == CardStatus.ACTIVE || c.status == CardStatus.EXPIRED;
        LinearLayout r = new LinearLayout(requireContext());
        box.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        MaterialButton unlock = button(r, "Xác thực PIN để xem dữ liệu trên thẻ", true, 1, v ->
                PinSheet.show(this, c.id, "Xác thực PIN để đọc dữ liệu trên thẻ", c.holderName, new PinSheet.Listener() {
                    @Override public void onVerified(String token) { dev.readProtected(token); }

                    @Override public void onBlocked() { go(R.id.puk, args("id", c.id)); }
                }));
        unlock.setEnabled(usable && !blocked);
        if (blocked) {
            TextView n = center(box, "PIN đã bị khóa · cần mở khóa bằng PUK ›", 12, R.color.sl_red, true);
            n.setPadding(0, Ui.dp(requireContext(), 10), 0, 0);
            n.setOnClickListener(v -> go(R.id.puk, args("id", c.id)));
        } else if (!usable) {
            center(box, "Thẻ " + c.status.label.toLowerCase() + " · không thể đọc dữ liệu bảo vệ", 12, R.color.sl_red, true)
                    .setPadding(0, Ui.dp(requireContext(), 10), 0, 0);
        }
    }

    /** Sau khi PIN đúng: dữ liệu đọc từ chip, mở ra bằng hiệu ứng giãn chiều cao + mờ dần. */
    private void secured(LinearLayout p, CardProtectedData d) {
        SmartCard c = d.card;
        LinearLayout card = Steps.infoCard(p, 12);
        card.setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
        source(card, R.drawable.ic_lock_open, "TRÊN THẺ · ĐỌC SAU XÁC THỰC PIN", R.color.sl_ok_soft, R.color.sl_green_dark);
        LinearLayout money = pair(grid(card, 4));
        cell(money, "Số dư trên thẻ", Fmt.money(c.balance), R.color.sl_green_text, 20, false);
        cell(money, "Nợ phạt", Fmt.money(c.debt), c.debt > LibraryRules.DEBT_LIMIT ? R.color.sl_red : R.color.sl_navy, 20, false);

        int h = Ui.dp(requireContext(), 16);
        TextView head = new TextView(requireContext());
        head.setText("Sách đang mượn (" + d.books.size() + "/" + LibraryRules.MAX_LOANS + ")");
        head.setTextSize(12);
        head.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        head.setTextColor(Ui.color(requireContext(), R.color.sl_navy));
        head.setPadding(h, Ui.dp(requireContext(), 8), h, Ui.dp(requireContext(), 2));
        card.addView(head);
        if (d.books.isEmpty()) {
            TextView none = new TextView(requireContext());
            none.setText("Không có sách nào ghi trên thẻ");
            none.setTextSize(12);
            none.setTextColor(Ui.color(requireContext(), R.color.sl_text_muted));
            none.setPadding(h, Ui.dp(requireContext(), 6), h, Ui.dp(requireContext(), 6));
            card.addView(none);
        }
        for (BookCopy bk : d.books) bookRow(card, bk);

        LinearLayout info = new LinearLayout(requireContext());
        info.setOrientation(LinearLayout.VERTICAL);
        info.setDividerDrawable(requireContext().getDrawable(R.drawable.divider));
        info.setShowDividers(LinearLayout.SHOW_DIVIDER_BEGINNING | LinearLayout.SHOW_DIVIDER_MIDDLE);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = Ui.dp(requireContext(), 6);
        card.addView(info, ilp);
        Rows.add(info, "Hồ sơ mã hóa", "Đã giải mã · " + (TextUtils.isEmpty(c.faculty) ? "—" : c.faculty));
        Rows.add(info, "Hạn sử dụng", Fmt.date(c.expiresAt), c.status == CardStatus.EXPIRED || expiringSoon(c) ? R.color.sl_amber : 0, false);
        Rows.mono(info, "Counter giao dịch", Fmt.counter(c.counter));
        Rows.add(info, "Lịch sử trên thẻ", c.history.size() + "/" + LibraryRules.MAX_CARD_HISTORY + " bản ghi");
        if (c.hasMismatch()) {
            Steps.note(p, "Counter trên thẻ " + Fmt.counter(c.counter) + " khác nhật ký Backend " + Fmt.counter(c.journalCounter)
                    + " — kiểm tra tại Trung tâm đối soát.", Steps.Tone.AMBER).setOnClickListener(v -> go(R.id.recon));
        }
        if (revealed != d.readAt) {
            revealed = d.readAt;
            reveal(card);
        }
    }

    private void bookRow(LinearLayout parent, BookCopy bk) {
        LinearLayout r = new LinearLayout(requireContext());
        r.setGravity(Gravity.CENTER_VERTICAL);
        int h = Ui.dp(requireContext(), 16), v = Ui.dp(requireContext(), 7);
        r.setPadding(h, v, h, v);
        View cover = new View(requireContext());
        cover.setBackgroundResource(R.drawable.bg_round4);
        Ui.tint(cover, bk.coverBg);
        r.addView(cover, new LinearLayout.LayoutParams(Ui.dp(requireContext(), 24), Ui.dp(requireContext(), 34)));
        TextView t = new TextView(requireContext());
        t.setText(bk.bookTitle);
        t.setTextSize(13);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setTextColor(Ui.color(requireContext(), R.color.sl_navy));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tl.setMarginStart(Ui.dp(requireContext(), 10));
        tl.setMarginEnd(Ui.dp(requireContext(), 8));
        r.addView(t, tl);
        TextView id = new TextView(requireContext());
        id.setText(bk.id);
        id.setTextSize(11);
        id.setTypeface(Typeface.MONOSPACE);
        id.setTextColor(Ui.color(requireContext(), R.color.sl_text_muted));
        r.addView(id);
        parent.addView(r);
    }

    /** Giãn chiều cao 0 → đủ (450ms), mờ dần và trượt xuống 8dp. */
    private void reveal(View v) {
        int w = b.rdPanel.getWidth() - b.rdPanel.getPaddingLeft() - b.rdPanel.getPaddingRight();
        if (w <= 0) return;
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int target = v.getMeasuredHeight();
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        lp.height = 0;
        v.setLayoutParams(lp);
        v.setAlpha(0f);
        v.setTranslationY(-Ui.dp(requireContext(), 8));
        ValueAnimator grow = ValueAnimator.ofInt(0, target);
        grow.setDuration(450);
        grow.setInterpolator(new FastOutSlowInInterpolator());
        grow.addUpdateListener(a -> {
            ViewGroup.LayoutParams l = v.getLayoutParams();
            l.height = (int) a.getAnimatedValue();
            v.setLayoutParams(l);
        });
        grow.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                ViewGroup.LayoutParams l = v.getLayoutParams();
                l.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                v.setLayoutParams(l);
            }
        });
        grow.start();
        v.animate().alpha(1f).translationY(0).setStartDelay(120).setDuration(350).setInterpolator(new FastOutSlowInInterpolator()).start();
    }

    // ---------- Remote: Card Session REST (M1) ----------

    private String remoteErrorCode() {
        CardSessionLifecycle l = dev.remoteSession().getValue();
        return l == null || l.errorCode() == null ? "" : l.errorCode();
    }

    private void remotePanel(LinearLayout p, State st) {
        switch (st) {
            case CONNECTED: {
                CardSession s = remoteSession();
                if (s == null) return;
                remoteStatus(p, s);
                remoteProtected(p, s.status);
                arch(p);
                CardSessionLifecycle l = dev.remoteSession().getValue();
                boolean refreshing = l != null && l.isRefreshing();
                changePinButton(p, s.status, refreshing);
                unblockButton(p, s.status, refreshing);
                LinearLayout r = row(p);
                button(r, "Rút thẻ · đóng phiên", false, 1, v -> dev.eject());
                MaterialButton again = button(r, refreshing ? "Đang đọc…" : "Đọc lại trạng thái", true, 1, v -> dev.refreshStatus());
                again.setEnabled(!refreshing);
                break;
            }
            case ERROR: {
                String msg = dev.error().getValue();
                String code = remoteErrorCode();
                TextView err = Steps.note(p, "Không có phiên làm việc với thẻ\n" + (msg == null ? "" : msg)
                        + (code.isEmpty() ? "" : "\nMã lỗi: " + code), Steps.Tone.RED);
                Ui.shake(err);
                LinearLayout r = row(p);
                button(r, "Chọn đầu đọc", false, 1, v -> dev.acknowledge());
                button(r, "Thử lại", true, 1, v -> dev.retry());
                break;
            }
            default: readerPicker(p, st == State.REMOVED);
        }
    }

    /**
     * M3-PIN: "Đổi PIN thẻ" (REST change-pin) chỉ bật khi thẻ ACTIVE, còn lượt PIN, đã có CardID trong MySQL và không có
     * request khác trên phiên. Lý do bị khoá được ghi ngay dưới nút.
     */
    private void changePinButton(LinearLayout p, ChipStatus c, boolean refreshing) {
        if (com.smartlibrary.app.repository.RepositoryProvider.cardPinChange() == null || c == null) return;
        CardPinGate g = dev.pinGate().getValue();
        boolean gateBusy = g != null && g.isBusy();
        String why = null;
        if (!ChipStatus.ACTIVE.equals(c.appletState)) why = "Chỉ đổi PIN cho thẻ ACTIVE (hiện " + c.appletState + ").";
        else if (c.pinTriesLeft <= 0) why = "PIN đã bị khoá — cần PUK.";
        else if (c.cardId == null) why = "Thẻ chưa có trong hồ sơ thư viện (MySQL).";
        MaterialButton btn = button(row(p), "Đổi PIN thẻ", false, 1, v -> go(R.id.remoteChangePin));
        btn.setIconResource(R.drawable.ic_key);
        btn.setEnabled(why == null && !refreshing && !gateBusy);
        if (why != null) Steps.caption(p, why);
    }

    /** M3: Mở khoá / đặt lại PIN bằng PUK (REST unblock) — thẻ ACTIVE hoặc PIN_BLOCKED, còn lượt PUK, có CardID. */
    private void unblockButton(LinearLayout p, ChipStatus c, boolean refreshing) {
        if (com.smartlibrary.app.repository.RepositoryProvider.cardUnblock() == null || c == null || c.cardId == null) return;
        boolean blocked = ChipStatus.PIN_BLOCKED.equals(c.appletState) || c.pinTriesLeft <= 0;
        if (!blocked && !ChipStatus.ACTIVE.equals(c.appletState)) return;
        CardPinGate g = dev.pinGate().getValue();
        MaterialButton btn = button(row(p), blocked ? "Mở khoá PIN bằng PUK" : "Quên PIN · đặt lại bằng PUK", blocked, 1,
                v -> go(R.id.remoteUnblock));
        btn.setIconResource(R.drawable.ic_lock_open);
        btn.setEnabled(c.pukTriesLeft != 0 && !refreshing && !(g != null && g.isBusy()));
        if (c.pukTriesLeft == 0) Steps.caption(p, "Đã hết lượt thử PUK.");
    }

    /** M3: sửa hồ sơ chip (SET_INFO) và ảnh chip (GET/SET_PHOTO) — chỉ sau VERIFY_PIN. */
    private void chipDataButtons(LinearLayout p) {
        boolean prof = com.smartlibrary.app.repository.RepositoryProvider.cardProfileWrite() != null;
        boolean photo = com.smartlibrary.app.repository.RepositoryProvider.cardPhoto() != null;
        if (!prof && !photo) return;
        LinearLayout r = row(p);
        if (prof) button(r, "Sửa hồ sơ trên chip", false, 1, v -> go(R.id.remoteCardProfile)).setIconResource(R.drawable.ic_edit);
        if (photo) button(r, "Ảnh trên chip", false, 1, v -> go(R.id.remoteCardPhoto)).setIconResource(R.drawable.ic_camera);
    }

    /** Danh sách Virtual Reader do Backend báo; chỉ đầu đọc {@code configured} mở được phiên. */
    private void readerPicker(LinearLayout p, boolean removed) {
        center(p, removed ? "Đã rút thẻ · phiên đã đóng" : "Chọn đầu đọc ảo", 18, R.color.sl_navy, true);
        center(p, removed ? "Backend đã reset thẻ và giải phóng đầu đọc."
                : "Đầu đọc PC/SC do Backend báo. Đặt thẻ vào đầu đọc trong JCIDE rồi nhấn Cắm thẻ.", 13, R.color.sl_text_muted, false);
        if (Boolean.TRUE.equals(dev.readersLoading().getValue())) {
            LinearLayout box = new LinearLayout(requireContext());
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            box.setPadding(0, Ui.dp(requireContext(), 12), 0, 0);
            box.addView(spinner());
            p.addView(box);
            return;
        }
        String err = dev.readersError().getValue();
        List<VirtualReader> list = dev.readers().getValue();
        if (err != null) {
            Steps.note(p, err, Steps.Tone.RED);
        } else if (list != null && list.isEmpty()) {
            Steps.note(p, "Backend không báo đầu đọc nào (PC/SC đang tắt hoặc JCIDE chưa chạy).", Steps.Tone.AMBER);
        } else if (list != null) {
            String sel = dev.selectedReader();
            for (VirtualReader v : list) {
                boolean chosen = v.name.equals(sel);
                String text = v.name + "\n" + (v.cardPresent ? "Có thẻ" : "Không có thẻ")
                        + (v.configured ? " · đầu đọc của Backend" : " · chưa cấu hình");
                MaterialButton btn = button(row(p), text, chosen, 1, x -> dev.selectReader(v.name));
                btn.setEnabled(v.configured);
            }
        }
        LinearLayout r = row(p);
        button(r, "Tải lại", false, 1, v -> dev.loadReaders());
        MaterialButton insert = button(r, "Cắm thẻ · mở phiên", true, 1.4f, v -> dev.openSession());
        insert.setIconResource(R.drawable.ic_card);
        insert.setEnabled(dev.selectedReader() != null);
        Ui.slideIn(p, 0);
    }

    private static int appletColor(ChipStatus c) {
        switch (c.appletState) {
            case ChipStatus.ACTIVE: return R.color.sl_green_text;
            case ChipStatus.PIN_BLOCKED: case ChipStatus.DESTROYED: return R.color.sl_red;
            default: return R.color.sl_text_muted;
        }
    }

    /** Chỉ hiển thị đúng những gì Backend vừa đọc bằng GET_STATUS + tra cứu MySQL. */
    private void remoteStatus(LinearLayout p, CardSession s) {
        ChipStatus c = s.status;
        LinearLayout card = Steps.infoCard(p, 0);
        card.setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
        source(card, R.drawable.ic_memory, "JAVA CARD · GET_STATUS", R.color.sl_bg_note, R.color.sl_admin);
        LinearLayout g = grid(card, 14);
        LinearLayout r1 = pair(g);
        cell(r1, "CardUID", c.cardUid, R.color.sl_navy, 13, true);
        cell(r1, "Applet State", c.appletState, appletColor(c), 12, true);
        LinearLayout r2 = pair(g);
        cell(r2, "Lần thử PIN còn lại", c.pinTriesLeft <= 0 ? "0 · đã khóa" : String.valueOf(c.pinTriesLeft),
                c.pinTriesLeft <= 0 ? R.color.sl_red : R.color.sl_navy, 15, false);
        cell(r2, "Lần thử PUK còn lại", String.valueOf(c.pukTriesLeft),
                c.pukTriesLeft <= 2 ? R.color.sl_red : R.color.sl_navy, 15, false);

        source(card, R.drawable.ic_database, "BACKEND · MYSQL (tra theo CardID)", R.color.sl_bg_note, R.color.sl_blue);
        LinearLayout info = new LinearLayout(requireContext());
        info.setOrientation(LinearLayout.VERTICAL);
        info.setDividerDrawable(requireContext().getDrawable(R.drawable.divider));
        info.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        card.addView(info);
        Rows.add(info, "Thẻ trong hệ thống", c.cardId != null ? "#" + c.cardId
                : c.isBlank() ? "Thẻ trắng · chưa phát hành" : "Chưa đăng ký trong MySQL");
        Rows.add(info, "Sinh viên", c.studentId == null ? "—" : "#" + c.studentId);
        Rows.add(info, "Đọc lúc", Fmt.isoInstant(c.readAt));
        Rows.mono(info, "Phiên", shortId(s.sessionId));
        Rows.add(info, "Đầu đọc", s.readerName == null ? "—" : s.readerName);
        // idleExpiresAt chỉ đúng lúc mở phiên; Backend gia hạn sau mỗi request (M2B.2: Eject +4 phút vẫn 204) → không hiện mốc cũ.
        Rows.add(info, "Tự đóng khi không dùng", "2 phút sau lần dùng cuối");
        Ui.slideIn(card, 0);
    }

    private static String shortId(String id) { return id == null ? "—" : id.length() > 8 ? id.substring(0, 8) + "…" : id; }

    /**
     * Dữ liệu bảo vệ (M2). Trước VERIFY_PIN thành công chỉ có trạng thái thẻ ở trên; hồ sơ GET_INFO chỉ
     * hiện khi {@link CardPinGate.Phase#UNLOCKED}. REST M2 DRAFT §3–4; cổng UNAVAILABLE khi tắt cờ remoteCardPin.
     */
    private void remoteProtected(LinearLayout p, ChipStatus c) {
        CardPinGate g = dev.pinGate().getValue();
        CardPinGate.Phase ph = g == null ? CardPinGate.Phase.UNAVAILABLE : g.phase();
        secure(ph == CardPinGate.Phase.UNLOCKED);
        switch (ph) {
            case UNLOCKED: {
                ProtectedProfile pr = g.profile();
                if (pr == null) return;
                LinearLayout card = Steps.infoCard(p, 12);
                card.setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
                source(card, R.drawable.ic_memory, "JAVA CARD · GET_INFO (sau VERIFY_PIN)", R.color.sl_bg_note, R.color.sl_green_text);
                LinearLayout info = new LinearLayout(requireContext());
                info.setOrientation(LinearLayout.VERTICAL);
                info.setDividerDrawable(requireContext().getDrawable(R.drawable.divider));
                info.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
                card.addView(info);
                Rows.mono(info, "MSSV trên thẻ", pr.studentCode);
                Rows.add(info, "Họ và tên", pr.fullName);
                Rows.add(info, "Ngày sinh", pr.birthDate == null ? "Không có trên thẻ" : Fmt.isoDate(pr.birthDate));
                Rows.add(info, "Lớp / Khoa", pr.classDepartment == null || pr.classDepartment.isEmpty() ? "—" : pr.classDepartment);
                Rows.add(info, "Hạn thẻ", pr.expiryDate == null ? "—" : Fmt.isoDate(pr.expiryDate));
                if (pr.readAt != null) Rows.add(info, "Đọc lúc", Fmt.isoInstant(pr.readAt));
                Steps.note(p, "Dữ liệu đọc trực tiếp từ chip. Rút thẻ hoặc đóng phiên sẽ xoá khỏi màn hình.", Steps.Tone.GREEN);
                chipDataButtons(p);
                return;
            }
            case VERIFYING: case LOADING_PROFILE: {
                lockedBox(p, ph == CardPinGate.Phase.VERIFYING ? "Đang xác thực PIN trên thẻ…" : "PIN đúng · đang đọc hồ sơ trên thẻ…", false);
                return;
            }
            case VERIFIED: {
                lockedBox(p, "PIN đã xác thực nhưng chưa đọc được hồ sơ." + (g.message() == null ? "" : "\n" + g.message()), false);
                button(row(p), "Đọc lại hồ sơ", true, 1, v -> dev.reloadProtectedProfile());
                chipDataButtons(p);
                return;
            }
            case BLOCKED: {
                lockedBox(p, "Dữ liệu bảo vệ chỉ đọc được sau VERIFY_PIN." + (g.message() == null ? "" : "\n" + g.message()), true);
                return;
            }
            case NOT_ISSUED: {
                lockedBox(p, "Thẻ trắng (BLANK) chưa được phát hành nên chưa có PIN và hồ sơ trên thẻ.", false);
                return;
            }
            case DESTROYED: {
                lockedBox(p, "Thẻ đã bị huỷ (nhập sai PUK quá số lần). Không đọc được dữ liệu bảo vệ.", false);
                return;
            }
            case LOCKED: {
                lockedBox(p, "Hồ sơ, sách đang mượn, số dư và nợ trên thẻ chỉ đọc sau VERIFY_PIN.", false);
                int tries = g.triesLeft() >= 0 ? g.triesLeft() : c.pinTriesLeft;
                PinPadView pad = Steps.pinPad(p, "Sinh viên tự nhập PIN (4–6 chữ số)", "Thủ thư không hỏi, không ghi lại PIN", 6);
                pad.setHint("Còn " + tries + "/3 lần thử · sai 3 lần thẻ bị khoá");
                if (g.message() != null) pad.showError(g.message());
                MaterialButton ok = button(row(p), "Xác thực PIN", true, 1, null);
                ok.setEnabled(false);
                pad.setListener(n -> ok.setEnabled(n >= 4));
                ok.setOnClickListener(v -> {
                    char[] pin = pad.value().toCharArray();
                    pad.clear();
                    dev.verifyPin(pin); // mảng pin bị xoá bên trong
                });
                return;
            }
            default: {
                lockedBox(p, "Hồ sơ, sách đang mượn, số dư và nợ trên thẻ chỉ đọc sau VERIFY_PIN.", false);
                MaterialButton wait = button(row(p), "Xác thực PIN · chưa bật (smartlib.remoteCardPin)", false, 1, null);
                wait.setEnabled(false);
            }
        }
    }

    private boolean secureHeld;

    /** FLAG_SECURE trong lúc hồ sơ bảo vệ đang hiển thị. */
    private void secure(boolean on) {
        if (on == secureHeld) return;
        secureHeld = on;
        if (on) SecureScreen.acquire(getActivity());
        else SecureScreen.release(getActivity());
    }

    /** Hộp khoá: chưa có dữ liệu bảo vệ. */
    private void lockedBox(LinearLayout p, String text, boolean blocked) {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackgroundResource(R.drawable.bg_dashed_box);
        int pad = Ui.dp(requireContext(), 14);
        box.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(requireContext(), 12);
        p.addView(box, lp);
        ImageView ic = new ImageView(requireContext());
        ic.setImageResource(R.drawable.ic_lock);
        ic.setImageTintList(ColorStateList.valueOf(Ui.color(requireContext(), R.color.sl_admin)));
        box.addView(ic, new LinearLayout.LayoutParams(Ui.dp(requireContext(), 28), Ui.dp(requireContext(), 28)));
        TextView t = center(box, text, 12, R.color.sl_text_body, false);
        t.setPadding(0, Ui.dp(requireContext(), 8), 0, 0);
        t.setLineSpacing(0, 1.3f);
        if (blocked) {
            center(box, "PIN đã bị khóa · cần thủ thư mở khóa bằng PUK", 12, R.color.sl_red, true)
                    .setPadding(0, Ui.dp(requireContext(), 10), 0, 0);
        }
    }

    /** Chú thích đường đi dữ liệu theo kiến trúc hệ thống. */
    private void arch(LinearLayout p) {
        TextView t = center(p, "Android → REST → CardGateway → Java Card Simulator", 10, R.color.sl_text_muted, false);
        t.setTypeface(Typeface.MONOSPACE);
        t.setPadding(0, Ui.dp(requireContext(), 12), 0, 0);
    }

    @Override
    public void onDestroyView() {
        secure(false);
        connecting(false);
        super.onDestroyView();
        b = null;
    }
}
