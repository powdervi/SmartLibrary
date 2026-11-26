package com.smartlibrary.app.ui.admin.card;

import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.google.android.material.textfield.TextInputLayout;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Forms;
import com.smartlibrary.app.ui.components.PinSheet;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.CardViewModel;

/** Đọc/sửa hồ sơ trên thẻ hoặc cập nhật ảnh thẻ (đều cần xác thực PIN). */
public class CardEditFragment extends BaseFragment {
    private FragmentScrollBinding b;
    private CardViewModel vm;
    private SmartCard card;
    private TextInputLayout fName, fFac, fCohort;
    private ImageView photo;
    private String photoUri;
    private ActivityResultLauncher<PickVisualMediaRequest> picker;

    @Override
    public void onCreate(@Nullable Bundle s) {
        super.onCreate(s);
        picker = registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
            if (uri == null || photo == null) return;
            photoUri = uri.toString();
            showPhoto();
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
        String id = arg("id");
        TopBar.setup(b.bar, true, photoMode() ? "Cập nhật ảnh thẻ" : "Hồ sơ trên thẻ", R.drawable.ic_close, v -> back());
        vm = new ViewModelProvider(this).get(CardViewModel.class);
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
            if (busy) { b.scrollProc.procTitle.setText(photoMode() ? "Đang nén và ghi ảnh lên chip…" : "Đang ghi hồ sơ lên thẻ…"); Ui.fadeIn(b.scrollProc.getRoot()); }
            else b.scrollProc.getRoot().setVisibility(View.GONE);
        });
        vm.op().observe(getViewLifecycleOwner(), e -> {
            Result<LibraryTransaction> r = e.take();
            if (r == null) return;
            if (r.isOk() || Result.UNKNOWN_RESULT.equals(r.code)) {
                toast(r.isOk() ? "Đã ghi lên thẻ · giao dịch " + r.data.id : r.message);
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
            LinearLayout box = new LinearLayout(requireContext());
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            photo = new ImageView(requireContext());
            photo.setBackgroundResource(R.drawable.bg_round14);
            photo.setClipToOutline(true);
            photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            photo.setElevation(Ui.dp(requireContext(), 4));
            box.addView(photo, new LinearLayout.LayoutParams(Ui.dp(requireContext(), 170), Ui.dp(requireContext(), 226)));
            p.addView(box);
            photoUri = card.photoUri;
            showPhoto();
            com.google.android.material.button.MaterialButton pick = (com.google.android.material.button.MaterialButton) getLayoutInflater().inflate(R.layout.btn_outline, p, false);
            pick.setText("Chọn ảnh chân dung 3×4");
            pick.setIconResource(R.drawable.ic_photo);
            pick.setOnClickListener(v -> picker.launch(new PickVisualMediaRequest.Builder()
                    .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(requireContext(), 16);
            p.addView(pick, lp);
            Steps.note(p, "· Ảnh được nén về 120×160 trước khi ghi lên chip\n· Ảnh cũ trên thẻ sẽ bị thay thế", Steps.Tone.GRAY);
            b.scrollPrimary.setOnClickListener(v -> {
                if (photoUri == null || photoUri.equals(card.photoUri)) { error("Chọn ảnh mới trước khi lưu."); return; }
                PinSheet.show(this, card.id, "Xác thực để ghi ảnh", card.holderName, token -> vm.updatePhoto(card.id, token, photoUri));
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
                PinSheet.show(this, card.id, "Xác thực để ghi hồ sơ", card.holderName,
                        token -> vm.updateProfile(card.id, token, Forms.text(fName), Forms.text(fFac), Forms.text(fCohort)));
            });
        }
        Ui.stagger(p, 0);
    }

    private void showPhoto() {
        if (photoUri == null) {
            photo.setImageResource(R.drawable.ic_person);
            photo.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.color(requireContext(), R.color.sl_border)));
            photo.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        } else {
            photo.setImageTintList(null);
            photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Glide.with(this).load(Uri.parse(photoUri)).centerCrop().into(photo);
        }
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; photo = null; }
}
