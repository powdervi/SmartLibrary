package com.smartlibrary.app.ui.admin.card;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.textfield.TextInputLayout;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Forms;
import com.smartlibrary.app.ui.components.PinSheet;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.PhotoCompressor;
import com.smartlibrary.app.utils.PhotoCompressor.Attempt;
import com.smartlibrary.app.utils.PhotoCompressor.Outcome;
import com.smartlibrary.app.utils.PhotoCompressor.Stage;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.CardViewModel;
import com.smartlibrary.app.viewmodel.PhotoViewModel;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Locale;

/**
 * Đọc/sửa hồ sơ trên thẻ, hoặc cập nhật ảnh thẻ (đều cần xác thực PIN).
 * Ảnh: cắt 3×4 → thu nhỏ → nén JPEG lặp cho tới khi số byte thực tế ≤ 3.072 B.
 */
public class CardEditFragment extends BaseFragment {
    private static final long STEP_MS = 240;

    private FragmentScrollBinding b;
    private CardViewModel vm;
    private PhotoViewModel pvm;
    private SmartCard card;
    private TextInputLayout fName, fFac, fCohort;
    private LinearLayout photoBox;
    private ActivityResultLauncher<PickVisualMediaRequest> picker;
    private final Handler ticks = new Handler(Looper.getMainLooper());
    /** Kết quả đang được "phát lại" từng bước nén, số bước đã hiện, đã hiện kết luận chưa. */
    private Outcome playing;
    private int shown;
    private boolean finished;
    private int savedBytes;

    @Override
    public void onCreate(@Nullable Bundle s) {
        super.onCreate(s);
        picker = registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
            if (uri != null) pvm.fromUri(requireContext().getContentResolver(), uri);
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    private boolean photoMode() { return "photo".equals(arg("mode")); }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        if (com.smartlibrary.app.repository.RepositoryProvider.isRemoteCardSession()) {
            // Remote: SET_INFO / SET_PHOTO / GET_PHOTO trên Card Session thật (REST M3) — KHÔNG dùng MockCardRepository.
            replace(photoMode() ? R.id.remoteCardPhoto : R.id.remoteCardProfile, null);
            return;
        }
        String id = arg("id");
        TopBar.setup(b.bar, true, photoMode() ? "Cập nhật ảnh thẻ" : "Hồ sơ trên thẻ", R.drawable.ic_close, v -> back());
        vm = new ViewModelProvider(this).get(CardViewModel.class);
        pvm = new ViewModelProvider(this).get(PhotoViewModel.class);
        b.scrollProc.procTitle.setText("Đang đọc hồ sơ từ thẻ qua Backend…");
        b.scrollProc.procSub.setText("Không rút thẻ khỏi đầu đọc");
        b.scrollProc.getRoot().setVisibility(View.VISIBLE);
        vm.card.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            b.scrollProc.getRoot().setVisibility(View.GONE);
            if (!r.isOk()) { error(r.message); return; }
            if (card == null) { card = r.data; build(); }
        });
        vm.busy().observe(getViewLifecycleOwner(), busy -> {
            if (busy) { b.scrollProc.procTitle.setText(photoMode() ? "Đang gửi ảnh đã nén (mô phỏng)…" : "Đang ghi hồ sơ lên thẻ…"); Ui.fadeIn(b.scrollProc.getRoot()); }
            else b.scrollProc.getRoot().setVisibility(View.GONE);
        });
        vm.op().observe(getViewLifecycleOwner(), e -> {
            Result<LibraryTransaction> r = e.take();
            if (r == null) return;
            if (r.isOk()) {
                toast(photoMode() ? "Đã lưu ảnh " + Fmt.bytes(savedBytes) + " (mô phỏng)" : "Đã lưu hồ sơ thẻ · giao dịch " + r.data.id);
                back();
            } else if (Result.UNKNOWN_RESULT.equals(r.code)) {
                toast(r.message);
                back();
            } else error(r.message);
        });
        vm.get(id);
    }

    private void build() {
        LinearLayout p = b.scrollContent;
        Ui.show(b.scrollFooter, true);
        b.scrollPrimary.setText("Lưu và ghi lên thẻ");
        if (photoMode()) {
            TextView sim = Steps.note(p, "Mô phỏng trên ứng dụng: cắt, thu nhỏ và nén JPEG chạy trên thiết bị. Prototype chưa truyền ảnh thật xuống thẻ.", Steps.Tone.AMBER);
            sim.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_science, 0, 0, 0);
            photoBox = new LinearLayout(requireContext());
            photoBox.setOrientation(LinearLayout.VERTICAL);
            p.addView(photoBox);
            b.scrollPrimary.setOnClickListener(v -> save());
            pvm.working().observe(getViewLifecycleOwner(), w -> renderPhoto());
            pvm.outcome().observe(getViewLifecycleOwner(), o -> {
                if (o != playing) play(o);
                renderPhoto();
            });
        } else {
            Steps.caption(p, "Hồ sơ đọc từ thẻ " + card.cardNo + " qua Backend.");
            Forms.readOnly(p, "MSSV (không sửa được)", card.studentCode);
            fName = Forms.field(p, "Họ và tên", card.holderName, 0);
            fFac = Forms.field(p, "Khoa", card.faculty, 0);
            fCohort = Forms.field(p, "Khóa", card.cohort, android.text.InputType.TYPE_CLASS_TEXT);
            b.scrollPrimary.setOnClickListener(v -> {
                boolean ok = true;
                if (Forms.text(fName).length() < 2) { fName.setError("Nhập họ tên"); ok = false; } else fName.setError(null);
                if (Forms.text(fFac).isEmpty()) { fFac.setError("Nhập khoa"); ok = false; } else fFac.setError(null);
                if (!ok) { Ui.shake(p); return; }
                PinSheet.show(this, card.id, "Xác thực để ghi hồ sơ lên thẻ", card.holderName,
                        token -> vm.updateProfile(card.id, token, Forms.text(fName), Forms.text(fFac), Forms.text(fCohort)));
            });
        }
        Ui.stagger(p, 0);
    }

    // ============================== Ảnh thẻ ==============================

    private boolean compressing(Outcome o) { return o != null && (o.stage == Stage.OK || o.stage == Stage.TOO_BIG); }

    /** Phát lại các lần nén thử, mỗi bước cách 240ms, rồi hiện kết luận. */
    private void play(Outcome o) {
        ticks.removeCallbacksAndMessages(null);
        playing = o;
        shown = 0;
        finished = !compressing(o);
        if (finished) return;
        int n = o.attempts.size();
        for (int i = 1; i <= n; i++) {
            int k = i;
            ticks.postDelayed(() -> { shown = k; renderPhoto(); }, STEP_MS * i);
        }
        ticks.postDelayed(() -> { finished = true; renderPhoto(); }, STEP_MS * n + 300);
    }

    private void renderPhoto() {
        if (b == null || photoBox == null) return;
        Outcome o = pvm.outcome().getValue();
        boolean ready = o != null && o.stage == Stage.OK && finished;
        b.scrollPrimary.setEnabled(ready && !Boolean.TRUE.equals(vm.busy().getValue()));
        photoBox.removeAllViews();
        if (Boolean.TRUE.equals(pvm.working().getValue())) { working(); return; }
        if (!compressing(o)) { pick(o); return; }
        work(o);
    }

    private void working() {
        LinearLayout box = card(photoBox, 12);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        CircularProgressIndicator spin = new CircularProgressIndicator(requireContext());
        spin.setIndeterminate(true);
        spin.setIndicatorColor(Ui.color(requireContext(), R.color.sl_admin));
        spin.setTrackColor(Ui.color(requireContext(), R.color.sl_key_pressed));
        box.addView(spin);
        text(box, "Đang cắt và nén ảnh…", 14, R.color.sl_navy, true).setGravity(Gravity.CENTER);
    }

    private void pick(@Nullable Outcome o) {
        LinearLayout drop = new LinearLayout(requireContext());
        drop.setOrientation(LinearLayout.VERTICAL);
        drop.setGravity(Gravity.CENTER_HORIZONTAL);
        drop.setBackgroundResource(R.drawable.bg_dashed_box);
        int pv = Ui.dp(requireContext(), 26);
        drop.setPadding(Ui.dp(requireContext(), 16), pv, Ui.dp(requireContext(), 16), pv);
        android.util.TypedValue ripple = new android.util.TypedValue();
        requireContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        drop.setForeground(requireContext().getDrawable(ripple.resourceId));
        drop.setOnClickListener(v -> picker.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));
        ImageView ic = new ImageView(requireContext());
        ic.setImageResource(R.drawable.ic_add_photo);
        ic.setImageTintList(ColorStateList.valueOf(Ui.color(requireContext(), R.color.sl_admin)));
        drop.addView(ic, new LinearLayout.LayoutParams(Ui.dp(requireContext(), 34), Ui.dp(requireContext(), 34)));
        text(drop, "Chọn ảnh chân dung", 15, R.color.sl_navy, true).setGravity(Gravity.CENTER);
        text(drop, "JPG/PNG · tối đa 2 MB", 12, R.color.sl_text_muted, false).setGravity(Gravity.CENTER);
        photoBox.addView(drop, lp(12));

        LinearLayout row = new LinearLayout(requireContext());
        photoBox.addView(row, lp(8));
        chipButton(row, "Dùng ảnh mẫu", true, v -> pvm.sample(false));
        chipButton(row, "Ảnh khó nén", false, v -> pvm.sample(true));

        LinearLayout rules = card(photoBox, 8);
        text(rules, "· Cắt giữa theo tỉ lệ 3×4, thu nhỏ về 120×160 (tối thiểu 96×128)\n· Nén JPEG lặp, giảm dần chất lượng (thấp nhất q=0.35)\n· Payload cuối phải ≤ "
                + Fmt.bytes(LibraryRules.MAX_CARD_PHOTO_BYTES), 12, R.color.sl_text_body, false).setLineSpacing(0, 1.4f);

        if (o != null && (o.stage == Stage.SIZE_ERROR || o.stage == Stage.TYPE_ERROR)) {
            String msg = o.stage == Stage.SIZE_ERROR
                    ? "Ảnh “" + o.name + "” nặng " + mb(o.sourceBytes) + ", vượt giới hạn 2 MB. Vui lòng chọn ảnh khác."
                    : "Tệp “" + o.name + "” không phải ảnh JPG/PNG hợp lệ.";
            TextView err = Steps.note(photoBox, msg, Steps.Tone.RED);
            Ui.shake(err);
        }
    }

    private void work(Outcome o) {
        // Ảnh gốc → ảnh đã nén
        LinearLayout pair = card(photoBox, 12);
        pair.setOrientation(LinearLayout.HORIZONTAL);
        pair.setGravity(Gravity.CENTER);
        thumb(pair, o.source, 0);
        ImageView arrow = new ImageView(requireContext());
        arrow.setImageResource(R.drawable.ic_arrow_forward);
        arrow.setImageTintList(ColorStateList.valueOf(Ui.color(requireContext(), R.color.sl_green)));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(requireContext(), 22), Ui.dp(requireContext(), 22));
        alp.setMargins(Ui.dp(requireContext(), 10), 0, Ui.dp(requireContext(), 10), 0);
        pair.addView(arrow, alp);
        if (finished && o.stage == Stage.OK) {
            ImageView out = thumb(pair, o.preview, 0);
            if (justFinished()) Ui.pop(out, 0);
        } else {
            thumb(pair, null, finished ? R.drawable.ic_close : R.drawable.ic_hourglass)
                    .setImageTintList(ColorStateList.valueOf(Ui.color(requireContext(), finished ? R.color.sl_red : R.color.sl_dash_dark)));
        }

        Attempt last = shown > 0 ? o.attempts.get(shown - 1) : null;
        LinearLayout src = card(photoBox, 10);
        TextView st = text(src, "Nguồn  " + o.srcW + "×" + o.srcH + " · " + mb(o.sourceBytes) + " · " + o.name
                + "\nCắt    3×4 · " + o.cropW + "×" + o.cropH + " (giữa ảnh)"
                + "\nThu nhỏ " + (last == null ? "120×160" : last.w + "×" + last.h), 11, R.color.sl_text_body, false);
        st.setTypeface(Typeface.MONOSPACE);
        st.setLineSpacing(0, 1.4f);

        LinearLayout steps = card(photoBox, 10);
        text(steps, "Nén JPEG lặp · giới hạn " + Fmt.bytes(LibraryRules.MAX_CARD_PHOTO_BYTES), 12, R.color.sl_navy, true)
                .setPadding(0, 0, 0, Ui.dp(requireContext(), 6));
        for (int i = 0; i < shown; i++) {
            View r = attemptRow(steps, i + 1, o.attempts.get(i));
            if (i == shown - 1 && !finished) Ui.slideIn(r, 0);
        }

        if (finished) {
            if (o.stage == Stage.OK) {
                LinearLayout ok = tinted(photoBox, R.color.sl_ok_soft);
                LinearLayout head = new LinearLayout(requireContext());
                head.setGravity(Gravity.CENTER_VERTICAL);
                ok.addView(head);
                TextView t = text(head, "Ảnh đạt yêu cầu", 14, R.color.sl_green_dark, true);
                t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                TextView n = text(head, Fmt.bytes(o.fin.bytes) + " / " + Fmt.bytes(LibraryRules.MAX_CARD_PHOTO_BYTES), 18, R.color.sl_green_dark, false);
                n.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
                ProgressBar bar = bar(ok, o.fin.bytes, R.color.sl_green_text, 8);
                ((LinearLayout.LayoutParams) bar.getLayoutParams()).topMargin = Ui.dp(requireContext(), 8);
                text(ok, String.format(Locale.US, "JPEG %d×%d · q=%.2f · sau %d lần nén", o.fin.w, o.fin.h, o.fin.quality / 100f, o.attempts.size()),
                        11, R.color.sl_green_dark, false).setPadding(0, Ui.dp(requireContext(), 6), 0, 0);
                if (justFinished()) Ui.pop(ok, 0);
            } else {
                LinearLayout bad = tinted(photoBox, R.color.sl_red_soft);
                TextView t = text(bad, "Không thể nén ảnh xuống " + Fmt.bytes(LibraryRules.MAX_CARD_PHOTO_BYTES), 14, R.color.sl_red_dark, true);
                t.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_error, 0, 0, 0);
                t.setCompoundDrawablePadding(Ui.dp(requireContext(), 8));
                t.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.color(requireContext(), R.color.sl_red)));
                Attempt min = o.smallest();
                text(bad, "Ảnh nhỏ nhất còn dùng được vẫn nặng " + (min == null ? "—" : Fmt.bytes(min.bytes))
                        + ". Hãy chọn ảnh khác: nền trơn, ít chi tiết, đủ sáng.", 12, R.color.sl_red_dark, false)
                        .setPadding(0, Ui.dp(requireContext(), 6), 0, 0);
                if (justFinished()) Ui.shake(bad);
            }
            MaterialButton again = (MaterialButton) getLayoutInflater().inflate(R.layout.btn_outline, photoBox, false);
            again.setText("Chọn ảnh khác");
            again.setOnClickListener(v -> { ticks.removeCallbacksAndMessages(null); pvm.clear(); });
            photoBox.addView(again, lp(12));
            announced = o;
        }
    }

    /** Kết luận vừa xuất hiện lần đầu (chạy hiệu ứng một lần). */
    private Outcome announced;

    private boolean justFinished() { return announced != playing; }

    private View attemptRow(LinearLayout parent, int n, Attempt a) {
        LinearLayout r = new LinearLayout(requireContext());
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, Ui.dp(requireContext(), 4), 0, Ui.dp(requireContext(), 4));
        int color = a.fits() ? R.color.sl_green_text : R.color.sl_red;
        mono(r, "#" + n, 22, R.color.sl_text_body, Gravity.START);
        mono(r, String.format(Locale.US, "%d·q%02d", a.w, a.quality), 70, R.color.sl_text_body, Gravity.START);
        ProgressBar bar = bar(r, a.bytes, color, 6);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, Ui.dp(requireContext(), 6), 1);
        bl.setMarginEnd(Ui.dp(requireContext(), 8));
        bar.setLayoutParams(bl);
        mono(r, Fmt.bytes(a.bytes), 72, color, Gravity.END);
        parent.addView(r);
        return r;
    }

    private void save() {
        Outcome o = pvm.outcome().getValue();
        if (o == null || o.stage != Stage.OK || o.jpeg == null) { error("Chọn và nén ảnh đạt yêu cầu trước khi lưu."); return; }
        if (o.jpeg.length > LibraryRules.MAX_CARD_PHOTO_BYTES) { error("Ảnh vượt " + Fmt.bytes(LibraryRules.MAX_CARD_PHOTO_BYTES) + "."); return; }
        String uri;
        try {
            File dir = new File(requireContext().getFilesDir(), "card_photos");
            if (!dir.exists() && !dir.mkdirs()) throw new IOException("mkdirs");
            File f = new File(dir, card.id + "-" + System.currentTimeMillis() + ".jpg");
            try (FileOutputStream out = new FileOutputStream(f)) { out.write(o.jpeg); }
            uri = Uri.fromFile(f).toString();
        } catch (IOException e) {
            error("Không lưu được ảnh tạm trên thiết bị.");
            return;
        }
        int bytes = o.jpeg.length;
        PinSheet.show(this, card.id, "Xác thực để ghi ảnh lên thẻ", card.holderName, token -> {
            savedBytes = bytes;
            vm.updatePhoto(card.id, token, uri, bytes);
        });
    }

    // ---------- khối dựng nhỏ ----------

    private LinearLayout.LayoutParams lp(int topDp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l.topMargin = Ui.dp(requireContext(), topDp);
        return l;
    }

    private LinearLayout card(LinearLayout parent, int topDp) {
        LinearLayout l = new LinearLayout(requireContext());
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundResource(R.drawable.bg_round14);
        int h = Ui.dp(requireContext(), 14), v = Ui.dp(requireContext(), 12);
        l.setPadding(h, v, h, v);
        parent.addView(l, lp(topDp));
        return l;
    }

    private LinearLayout tinted(LinearLayout parent, int bg) {
        LinearLayout l = card(parent, 12);
        Ui.tint(l, Ui.color(requireContext(), bg));
        return l;
    }

    private TextView text(LinearLayout parent, String s, float size, int color, boolean medium) {
        TextView t = new TextView(requireContext());
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Ui.color(requireContext(), color));
        if (medium) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        parent.addView(t);
        return t;
    }

    private void mono(LinearLayout parent, String s, int widthDp, int color, int gravity) {
        TextView t = new TextView(requireContext());
        t.setText(s);
        t.setTextSize(11);
        t.setTypeface(Typeface.MONOSPACE);
        t.setGravity(gravity);
        t.setTextColor(Ui.color(requireContext(), color));
        parent.addView(t, new LinearLayout.LayoutParams(Ui.dp(requireContext(), widthDp), ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private ProgressBar bar(LinearLayout parent, int bytes, int color, int heightDp) {
        ProgressBar p = new ProgressBar(requireContext(), null, android.R.attr.progressBarStyleHorizontal);
        p.setProgressDrawable(requireContext().getDrawable(R.drawable.bg_progress_track));
        p.setMax(LibraryRules.MAX_CARD_PHOTO_BYTES);
        p.setProgress(Math.min(bytes, LibraryRules.MAX_CARD_PHOTO_BYTES));
        p.setProgressTintList(ColorStateList.valueOf(Ui.color(requireContext(), color)));
        parent.addView(p, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(requireContext(), heightDp)));
        return p;
    }

    private ImageView thumb(LinearLayout parent, @Nullable Bitmap bmp, int icon) {
        ImageView iv = new ImageView(requireContext());
        iv.setBackgroundResource(R.drawable.bg_round12);
        Ui.tint(iv, Ui.color(requireContext(), R.color.sl_bg_gray));
        iv.setClipToOutline(true);
        if (bmp != null) {
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(bmp);
        } else {
            iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            iv.setImageResource(icon);
        }
        parent.addView(iv, new LinearLayout.LayoutParams(Ui.dp(requireContext(), 72), Ui.dp(requireContext(), 96)));
        return iv;
    }

    private void chipButton(LinearLayout row, String label, boolean primary, View.OnClickListener l) {
        TextView t = new TextView(requireContext());
        t.setText(label);
        t.setTextSize(12);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextColor(Ui.color(requireContext(), primary ? R.color.sl_admin : R.color.sl_text_body));
        t.setBackgroundResource(R.drawable.bg_round12);
        Ui.tint(t, Ui.color(requireContext(), primary ? R.color.sl_admin_soft : R.color.sl_bg_gray));
        int v = Ui.dp(requireContext(), 10);
        t.setPadding(v, v, v, v);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        if (row.getChildCount() > 0) p.setMarginStart(Ui.dp(requireContext(), 8));
        row.addView(t, p);
    }

    private static String mb(long n) {
        return n >= 1_048_576 ? String.format(Locale.US, "%.2f MB", n / 1_048_576f).replace('.', ',') : Math.round(n / 1024f) + " KB";
    }

    @Override
    public void onDestroyView() {
        ticks.removeCallbacksAndMessages(null);
        super.onDestroyView();
        b = null;
        photoBox = null;
        card = null;
        // Nếu View bị dựng lại giữa chừng thì hiện ngay toàn bộ các bước.
        if (playing != null) { shown = playing.attempts.size(); finished = true; }
    }
}
