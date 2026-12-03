package com.smartlibrary.app.ui.admin.card;

import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.admin.WizardFragment;
import com.smartlibrary.app.ui.components.Dialogs;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.Forms;
import com.smartlibrary.app.model.OneTimeSecret;
import com.smartlibrary.app.ui.components.PinPadView;
import com.smartlibrary.app.ui.components.PukOnce;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.SmartCardView;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.Wizard;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.CardViewModel;
import com.smartlibrary.app.viewmodel.PatronViewModel;

import java.security.SecureRandom;
import java.util.Calendar;
import java.util.List;

/** Wizard phát hành thẻ (Flow 2): UNISSUED → ACTIVE, không cho phát hành trùng. */
public class IssueCardFragment extends WizardFragment {
    private static final String[] STEPS = {"Chọn sinh viên", "Đầu đọc, thẻ & hạn", "Thiết lập PIN/PUK", "Ảnh thẻ", "Xem lại", "Hoàn tất"};
    private static final String[] READERS = {"READER-01 · Quầy lưu thông", "READER-02 · Quầy tự phục vụ"};
    private static final String[] TERMS = {"1 năm", "2 năm", "4 năm"};
    private PatronViewModel pvm;
    private CardViewModel cvm;
    private List<Reader> readers;
    private List<SmartCard> blanks;
    private Reader reader;
    private SmartCard blank;
    private String device = READERS[0];
    private int years = 2;
    private String pin, pinFirst, puk, photoUri;
    private PukOnce pukView;
    private PinPadView pad;
    private ImageView photo;
    private ActivityResultLauncher<PickVisualMediaRequest> picker;

    @Override
    public void onCreate(@Nullable Bundle s) {
        super.onCreate(s);
        picker = registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
            if (uri == null) return;
            photoUri = uri.toString();
            if (wz != null && wz.step() == 3) step(3);
        });
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        pvm = new ViewModelProvider(this).get(PatronViewModel.class);
        cvm = new ViewModelProvider(this).get(CardViewModel.class);
        wz = new Wizard(b, "Phát hành thẻ mới", STEPS, v -> { if (wz.step() <= 0 || wz.step() == 5) back(); else step(wz.step() - 1); });
        busyOverlay(cvm, "Đang cá nhân hóa thẻ…", "Ghi hồ sơ, ảnh, PIN và PUK");
        String presetReader = arg("reader"), presetCard = arg("card");
        pvm.readers.observe(getViewLifecycleOwner(), r -> {
            if (r == null || !r.isOk()) return;
            readers = r.data;
            for (Reader x : readers) if (x.id.equals(presetReader)) reader = x;
            if (wz.step() <= 0) step(0);
        });
        cvm.cards.observe(getViewLifecycleOwner(), r -> {
            if (r == null || !r.isOk()) return;
            blanks = r.data;
            for (SmartCard c : blanks) if (c.id.equals(presetCard)) blank = c;
            if (blank == null && !blanks.isEmpty()) blank = blanks.get(0);
            if (wz.step() == 1) step(1);
        });
        cvm.card.observe(getViewLifecycleOwner(), r -> {
            if (r == null || !r.isOk() || wz.step() != 5) return;
            SmartCardView v = new SmartCardView(requireContext());
            v.bind(r.data);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = Ui.dp(requireContext(), 16);
            b.wzContent.addView(v, 1, lp);
            Ui.receiptIn(v, 300);
        });
        cvm.op().observe(getViewLifecycleOwner(), e -> {
            Result<LibraryTransaction> r = e.take();
            if (r == null) return;
            if (r.isOk() || Result.UNKNOWN_RESULT.equals(r.code)) {
                // PUK chỉ còn trong OneTimeSecret để hiển thị MỘT lần; không giữ PIN/PUK dạng String.
                OneTimeSecret once = puk == null ? null : new OneTimeSecret(puk.toCharArray());
                pin = pinFirst = puk = null;
                LinearLayout p = wz.show(5);
                header(null);
                Steps.success(p, "Phát hành thẻ thành công", null);
                Steps.caption(p, "Bộ đếm khởi tạo 0000 · Lịch sử 0/30 bản ghi · Số dư 0đ").setGravity(Gravity.CENTER);
                if (once != null) pukView = PukOnce.show(requireActivity(), p, once, null);
                cvm.get(r.data.cardId);
                String cardId = r.data.cardId;
                wz.closeIcon();
                wz.primary("Xem thẻ", true, v -> replace(R.id.cardDetail, args("id", cardId)));
                wz.secondary("Xong", v -> back());
            } else error(r.message);
        });
        pvm.list(null, "nocard");
        cvm.list(null, "UNISSUED");
    }

    @Override
    public void onDestroyView() {
        // Rời màn hình trước khi xác nhận đã ghi PUK → xoá PUK, tắt FLAG_SECURE.
        if (pukView != null) { pukView.dispose(); pukView = null; }
        pin = pinFirst = puk = null;
        super.onDestroyView();
    }

    private static String genPuk() {
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) sb.append(r.nextInt(10));
        return sb.toString();
    }

    private long expiry() {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.YEAR, years);
        return c.getTimeInMillis();
    }

    private void step(int i) {
        LinearLayout p = wz.show(i);
        switch (i) {
            case 0:
                Steps.caption(p, "Sinh viên chưa có thẻ");
                if (readers != null && readers.isEmpty()) Steps.note(p, "Tất cả sinh viên đã có thẻ. Thêm bạn đọc mới trước.", Steps.Tone.GRAY);
                if (readers != null) for (Reader r : readers) {
                    ItemEntityBinding e = Steps.entity(p);
                    Entity.avatar(e, r.initials(), true);
                    Entity.text(e, r.fullName, r.studentCode + " · " + r.faculty, false);
                    Entity.selectable(e, reader != null && reader.id.equals(r.id));
                    e.getRoot().setOnClickListener(v -> { reader = r; step(0); });
                }
                wz.primary("Tiếp tục", reader != null, v -> step(1));
                break;
            case 1: {
                Steps.caption(p, "Đầu đọc");
                ChipGroup dg = Forms.chips(p, READERS, device);
                dg.setOnCheckedStateChangeListener((g, ids) -> { String x = Forms.checked(g); if (x != null) device = x; });
                Steps.caption(p, "Thẻ trắng trong đầu đọc");
                if (blanks == null || blanks.isEmpty()) Steps.note(p, "Không còn thẻ trắng (UNISSUED). Một thẻ chỉ được phát hành một lần.", Steps.Tone.RED);
                else {
                    String[] nos = new String[blanks.size()];
                    for (int k = 0; k < nos.length; k++) nos[k] = blanks.get(k).cardNo;
                    ChipGroup cg = Forms.chips(p, nos, blank == null ? null : blank.cardNo);
                    cg.setOnCheckedStateChangeListener((g, ids) -> {
                        String x = Forms.checked(g);
                        for (SmartCard c : blanks) if (c.cardNo.equals(x)) blank = c;
                    });
                }
                Steps.caption(p, "Hạn sử dụng");
                ChipGroup tg = Forms.chips(p, TERMS, years + " năm");
                LinearLayout info = Steps.infoCard(p, 12);
                Runnable fill = () -> {
                    info.removeAllViews();
                    Rows.add(info, "Sinh viên", reader.fullName);
                    Rows.mono(info, "MSSV", reader.studentCode);
                    Rows.add(info, "Khoa", reader.faculty);
                    Rows.add(info, "Ngày cấp", Fmt.date(System.currentTimeMillis()));
                    Rows.add(info, "Hết hạn", Fmt.date(expiry()), R.color.sl_green_text, false);
                };
                fill.run();
                tg.setOnCheckedStateChangeListener((g, ids) -> {
                    String x = Forms.checked(g);
                    if (x != null) { years = Integer.parseInt(x.substring(0, 1)); fill.run(); }
                });
                wz.primary("Tiếp tục", blank != null, v -> step(2));
                break;
            }
            case 2: {
                if (puk == null) puk = genPuk();
                pad = Steps.pinPad(p, pin != null ? "PIN đã được thiết lập" : (pinFirst == null ? "Sinh viên tự nhập PIN (4–6 chữ số)" : "Nhập lại PIN để xác nhận"), null, 6);
                pad.setHint(pin != null ? "Nhấn Tiếp tục" : "Không chia sẻ PIN với người khác");
                pad.setListener(n -> wz.enablePrimary(pin != null || n >= 4));
                ItemEntityBinding pk = Steps.entity(p);
                ((LinearLayout.LayoutParams) pk.getRoot().getLayoutParams()).topMargin = Ui.dp(requireContext(), 14);
                Entity.icon(pk, R.drawable.ic_key, R.color.sl_admin, R.color.sl_admin_soft);
                Entity.text(pk, "PUK · tạo khi phát hành", "8 chữ số, chỉ hiển thị MỘT lần ở bước Hoàn tất để ghi phiếu niêm phong", false);
                pk.entSub.setMaxLines(2);
                if (pin != null) Steps.note(p, "PIN đã khớp. Mã PIN chỉ được gửi tới Backend khi ghi thẻ và không lưu trên thiết bị.", Steps.Tone.GREEN);
                wz.primary(pin != null ? "Tiếp tục" : "Xác nhận PIN", pin != null, v -> {
                    if (pin != null) { step(3); return; }
                    String val = pad.value();
                    if (!LibraryRules.isValidPin(val)) { pad.showError("PIN gồm 4–6 chữ số"); return; }
                    if (pinFirst == null) { pinFirst = val; step(2); }
                    else if (pinFirst.equals(val)) { pin = val; step(2); }
                    else { pinFirst = null; pad.showError("PIN nhập lại không khớp. Nhập lại từ đầu."); p.postDelayed(() -> { if (b != null && wz.step() == 2) step(2); }, 900); }
                });
                break;
            }
            case 3: {
                LinearLayout box = new LinearLayout(requireContext());
                box.setGravity(Gravity.CENTER_HORIZONTAL);
                photo = new ImageView(requireContext());
                photo.setBackgroundResource(R.drawable.bg_round14);
                photo.setClipToOutline(true);
                photo.setElevation(Ui.dp(requireContext(), 4));
                box.addView(photo, new LinearLayout.LayoutParams(Ui.dp(requireContext(), 150), Ui.dp(requireContext(), 200)));
                p.addView(box);
                if (photoUri != null) { photo.setScaleType(ImageView.ScaleType.CENTER_CROP); Glide.with(this).load(Uri.parse(photoUri)).centerCrop().into(photo); }
                else {
                    photo.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                    photo.setImageResource(R.drawable.ic_person);
                    photo.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.color(requireContext(), R.color.sl_border)));
                }
                MaterialButton pick = (MaterialButton) getLayoutInflater().inflate(R.layout.btn_outline, p, false);
                pick.setText(photoUri == null ? "Chọn ảnh chân dung 3×4" : "Đổi ảnh");
                pick.setIconResource(R.drawable.ic_photo);
                pick.setOnClickListener(v -> picker.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = Ui.dp(requireContext(), 14);
                p.addView(pick, lp);
                Steps.note(p, "· Ảnh rõ mặt, nền sáng, tỉ lệ 3×4\n· JPG/PNG · được nén trước khi ghi lên thẻ\n· Có thể chụp trực tiếp tại quầy", Steps.Tone.GRAY);
                wz.primary(photoUri == null ? "Bỏ qua ảnh" : "Tiếp tục", true, v -> step(4));
                break;
            }
            case 4: {
                LinearLayout rows = Steps.infoCard(p, 0);
                Rows.add(rows, "Sinh viên", reader.fullName);
                Rows.mono(rows, "MSSV", reader.studentCode);
                Rows.add(rows, "Khoa", reader.faculty);
                Rows.mono(rows, "Mã thẻ", blank.cardNo);
                Rows.add(rows, "Đầu đọc", device);
                Rows.add(rows, "Hạn sử dụng", Fmt.date(expiry()));
                Rows.add(rows, "PIN", "Đã thiết lập (ẩn)");
                Rows.add(rows, "PUK", "Hiển thị một lần sau phát hành");
                Rows.add(rows, "Ảnh thẻ", photoUri == null ? "Không có" : "Đã chọn");
                Steps.note(p, "Giữ thẻ trắng trong đầu đọc trong suốt quá trình ghi dữ liệu.", Steps.Tone.AMBER);
                wz.primary("Phát hành thẻ", true, v -> Dialogs.confirm(requireContext(), R.drawable.ic_card, false,
                        "Phát hành thẻ " + blank.cardNo + "?", "Thẻ sẽ được cá nhân hóa cho " + reader.fullName + " và chuyển từ Thẻ trắng sang Hoạt động. Một thẻ chỉ được phát hành một lần.",
                        "Phát hành", null, x -> cvm.issue(blank.id, reader.id, pin, puk, years, photoUri)));
                break;
            }
        }
    }
}
