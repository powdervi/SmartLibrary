package com.smartlibrary.app.ui.components;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.android.material.button.MaterialButton;
import com.smartlibrary.app.R;
import com.smartlibrary.app.model.OneTimeSecret;
import com.smartlibrary.app.utils.Ui;

/**
 * Khối hiển thị PUK đúng MỘT lần sau phát hành thẻ.
 * <ul>
 *   <li>Bật {@link SecureScreen} trong lúc PUK trên màn hình (không screenshot/Recents).</li>
 *   <li>PUK không được log, không vào Bundle/LiveData; TextView tắt lưu trạng thái
 *   ({@code setSaveEnabled(false)}), không cho chọn/sao chép.</li>
 *   <li>Người dùng phải tích "Đã ghi PUK…" rồi bấm "Ẩn PUK" → {@link OneTimeSecret#wipe()}, không xem lại được.</li>
 *   <li>Rời màn hình trước khi xác nhận: gọi {@link #dispose} → cũng xoá PUK.</li>
 * </ul>
 */
public final class PukOnce {
    public interface OnDone { void done(); }

    private final Activity activity;
    private final OneTimeSecret secret;
    private boolean secured;

    private PukOnce(Activity a, OneTimeSecret s) { activity = a; secret = s; }

    /** Thêm khối vào {@code parent}. Trả về đối tượng để gọi {@link #dispose} khi rời màn hình. */
    public static PukOnce show(@NonNull Activity a, @NonNull LinearLayout parent, @NonNull OneTimeSecret puk, OnDone onDone) {
        PukOnce p = new PukOnce(a, puk);
        p.render(parent, onDone);
        return p;
    }

    private void render(LinearLayout parent, OnDone onDone) {
        String value = secret.reveal();
        if (value == null) {
            Steps.note(parent, "PUK đã được ẩn và không thể xem lại. Nếu thất lạc, cần quy trình cấp lại thẻ.", Steps.Tone.GRAY);
            return;
        }
        SecureScreen.acquire(activity);
        secured = true;

        LinearLayout box = Steps.infoCard(parent, 14);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Ui.dp(activity, 16);
        box.setPadding(pad, pad, pad, pad);
        Steps.caption(box, "MÃ PUK · CHỈ HIỂN THỊ MỘT LẦN").setGravity(Gravity.CENTER);
        TextView v = new TextView(activity);
        v.setText(group(value));
        v.setTextSize(30);
        v.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        v.setLetterSpacing(0.08f);
        v.setTextColor(Ui.color(activity, R.color.sl_navy));
        v.setGravity(Gravity.CENTER);
        v.setTextIsSelectable(false);
        v.setSaveEnabled(false);
        v.setLongClickable(false);
        v.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        v.setPadding(0, Ui.dp(activity, 6), 0, Ui.dp(activity, 6));
        box.addView(v);
        value = null;

        Steps.note(parent, "· PUK do thủ thư quản lý: ghi phiếu niêm phong, lưu theo quy trình của thư viện, không giao cho sinh viên.\n"
                + "· Thủ thư dùng PUK để mở khoá khi sinh viên nhập sai PIN 3 lần. Nhập sai PUK 5 lần thẻ bị huỷ vĩnh viễn.\n"
                + "· Không chụp ảnh, không gửi qua tin nhắn/email. Hệ thống không lưu và không hiển thị lại PUK.", Steps.Tone.AMBER);

        CheckBox ack = new CheckBox(activity);
        ack.setText("Tôi đã ghi PUK lên phiếu niêm phong");
        ack.setSaveEnabled(false);
        parent.addView(ack);

        MaterialButton hide = (MaterialButton) android.view.LayoutInflater.from(activity).inflate(R.layout.btn_outline, parent, false);
        hide.setText("Ẩn PUK");
        hide.setIconResource(R.drawable.ic_lock);
        hide.setEnabled(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(activity, 8);
        parent.addView(hide, lp);
        ack.setOnCheckedChangeListener((c, on) -> hide.setEnabled(on));
        hide.setOnClickListener(x -> {
            dispose();
            v.setText("•••• ••••");
            ack.setEnabled(false);
            hide.setEnabled(false);
            hide.setText("PUK đã được ẩn");
            if (onDone != null) onDone.done();
        });
    }

    /** Xoá PUK và tắt FLAG_SECURE. An toàn khi gọi nhiều lần. */
    public void dispose() {
        secret.wipe();
        if (secured) { secured = false; SecureScreen.release(activity); }
    }

    public boolean isDisposed() { return secret.isWiped(); }

    private static String group(String s) { return s.length() == 8 ? s.substring(0, 4) + " " + s.substring(4) : s; }
}
