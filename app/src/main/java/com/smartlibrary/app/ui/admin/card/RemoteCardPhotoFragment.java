package com.smartlibrary.app.ui.admin.card;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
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

import com.google.android.material.button.MaterialButton;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.SecureScreen;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Jpeg;
import com.smartlibrary.app.utils.PhotoCompressor;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.CardOpsViewModel;
import com.smartlibrary.app.viewmodel.CardWriteFlow;
import com.smartlibrary.app.viewmodel.CardWriteFlow.State;
import com.smartlibrary.app.viewmodel.PhotoReadFlow;
import com.smartlibrary.app.viewmodel.PhotoViewModel;
import com.smartlibrary.app.viewmodel.PhotoWriteFlow;

/**
 * M3 — Ảnh TRÊN CHIP qua Backend thật: đọc {@code GET /card-sessions/{id}/photo} (APDU 32) và ghi
 * {@code PUT /card-sessions/{id}/photo} (APDU 33). Ảnh chọn từ máy được cắt/nén JPEG ≤ 3.072 B
 * ({@link PhotoCompressor}). Ghi xong → đọc lại một lần và so khớp từng byte. Cần phiên đã VERIFY_PIN.
 * Ảnh trên chip khác ảnh đại diện trong MySQL ({@code avatar_url}).
 */
public class RemoteCardPhotoFragment extends BaseFragment {
    private FragmentScrollBinding b;
    private CardOpsViewModel vm;
    private PhotoViewModel pvm;
    private PhotoWriteFlow write;
    private PhotoReadFlow read;
    private LinearLayout chipBox, draftBox, status;
    private ActivityResultLauncher<PickVisualMediaRequest> picker;
    private boolean autoRead;
    private boolean readBackStarted;

    @Override
    public void onCreate(@Nullable Bundle s) {
        super.onCreate(s);
        picker = registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
            if (uri != null && pvm != null) pvm.fromUri(requireContext().getContentResolver(), uri);
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TopBar.setup(b.bar, true, "Ảnh trên chip", R.drawable.ic_close, v -> back());
        SecureScreen.acquire(getActivity());
        vm = new ViewModelProvider(this).get(CardOpsViewModel.class);
        pvm = new ViewModelProvider(this).get(PhotoViewModel.class);
        write = vm.photoWrite(device());
        read = vm.photoRead(device());
        LinearLayout p = b.scrollContent;
        if (write == null || read == null) {
            Steps.note(p, "Ảnh chip qua Backend chỉ có khi dùng Card Session thật (Remote).", Steps.Tone.AMBER);
            return;
        }
        Steps.note(p, "Ảnh JPEG lưu trên CHIP (tối đa 3.072 byte, 13 khối × 240 B). Khác ảnh đại diện trong MySQL.", Steps.Tone.BLUE);
        Steps.section(p, "Ảnh đọc từ chip (GET_PHOTO)");
        chipBox = Steps.infoCard(p, 8);
        Steps.section(p, "Ghi ảnh mới lên chip (SET_PHOTO)");
        draftBox = Steps.infoCard(p, 8);
        status = new LinearLayout(requireContext());
        status.setOrientation(LinearLayout.VERTICAL);
        p.addView(status);
        Ui.show(b.scrollFooter, true);
        b.scrollPrimary.setOnClickListener(v -> onPrimary());
        b.scrollSecondary.setVisibility(View.VISIBLE);
        b.scrollSecondary.setText("Chọn ảnh");
        b.scrollSecondary.setOnClickListener(v -> picker.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));
        pvm.outcome().observe(getViewLifecycleOwner(), o -> {
            if (o != null && o.stage == PhotoCompressor.Stage.OK && o.jpeg != null) vm.draftPhoto = o.jpeg.clone();
            render();
        });
        pvm.working().observe(getViewLifecycleOwner(), w -> render());
        vm.ticks().observe(getViewLifecycleOwner(), t -> { maybeReadBack(); render(); });
        device().remoteSession().observe(getViewLifecycleOwner(), l -> { write.sync(); render(); });
        if (!autoRead && read.state() == PhotoReadFlow.State.IDLE) { autoRead = true; read.read(); }
    }

    /** Ghi thành công → đọc lại đúng một lần để so khớp. */
    private void maybeReadBack() {
        if (write.state() == State.SUCCEEDED && !readBackStarted && !read.isBusy()) {
            readBackStarted = true;
            read.read();
        }
    }

    private void onPrimary() {
        if (write.isBusy() || read.isBusy()) return;
        if (write.canSubmit() && vm.draftPhoto != null) {
            readBackStarted = false;
            if (!write.submit(vm.draftPhoto)) Ui.shake(b.scrollContent);
            return;
        }
        if (write.state() == State.SUCCEEDED || !write.canSubmit()) { back(); return; }
        read.read();
    }

    private ImageView image(LinearLayout parent, byte[] jpeg) {
        Bitmap bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
        ImageView iv = new ImageView(requireContext());
        iv.setAdjustViewBounds(true);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (bmp != null) iv.setImageBitmap(bmp);
        parent.addView(iv, new LinearLayout.LayoutParams(Ui.dp(requireContext(), 120), Ui.dp(requireContext(), 160)));
        return iv;
    }

    private void render() {
        if (b == null || write == null || read == null) return;
        // --- Ảnh trên chip ---
        chipBox.removeAllViews();
        CardWriteFlow.Target t = write.target();
        if (t != null) Rows.mono(chipBox, "CardUID · CardID", t.cardUid + " · #" + t.cardId);
        switch (read.state()) {
            case LOADING: Steps.caption(chipBox, "Đang đọc ảnh từ chip…"); break;
            case LOADED: {
                byte[] ph = read.photo();
                if (ph != null) {
                    image(chipBox, ph);
                    Rows.add(chipBox, "Kích thước", ph.length + " byte · " + Jpeg.blocks(ph.length) + " khối");
                }
                break;
            }
            default:
                if (read.message() != null) Steps.caption(chipBox, read.message());
        }
        MaterialButton again = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        again.setText(read.isBusy() ? "Đang đọc…" : "Đọc lại ảnh từ chip");
        again.setEnabled(!read.isBusy() && !write.isBusy());
        again.setOnClickListener(v -> read.read());
        chipBox.addView(again);

        // --- Ảnh mới ---
        draftBox.removeAllViews();
        PhotoCompressor.Outcome o = pvm.outcome().getValue();
        if (Boolean.TRUE.equals(pvm.working().getValue())) Steps.caption(draftBox, "Đang cắt và nén ảnh…");
        else if (o != null && o.stage != PhotoCompressor.Stage.OK) {
            Steps.caption(draftBox, o.stage == PhotoCompressor.Stage.TOO_BIG
                    ? "Không nén được ảnh xuống ≤ 3.072 byte — chọn ảnh đơn giản hơn."
                    : "Chỉ nhận ảnh JPEG/PNG hợp lệ.");
        } else if (vm.draftPhoto != null) {
            image(draftBox, vm.draftPhoto);
            Rows.add(draftBox, "JPEG sau nén", vm.draftPhoto.length + " / " + Jpeg.MAX_CHIP_BYTES + " byte · "
                    + Jpeg.blocks(vm.draftPhoto.length) + " khối APDU");
        } else {
            Steps.caption(draftBox, "Chưa chọn ảnh. Bấm \"Chọn ảnh\" — ảnh được cắt 3×4 và nén JPEG ≤ 3.072 byte.");
        }

        // --- Trạng thái ghi ---
        status.removeAllViews();
        String m = write.message();
        b.scrollSecondary.setEnabled(write.canSubmit() && !Boolean.TRUE.equals(pvm.working().getValue()));
        b.scrollPrimary.setEnabled(!write.isBusy() && !read.isBusy());
        switch (write.state()) {
            case EDITING: case REJECTED:
                if (write.state() == State.REJECTED && m != null) Steps.note(status, m, Steps.Tone.RED);
                if (write.fieldErrors().get("photo") != null) Steps.note(status, write.fieldErrors().get("photo"), Steps.Tone.RED);
                b.scrollPrimary.setText(vm.draftPhoto == null ? "Đọc lại ảnh từ chip" : "Ghi ảnh lên chip");
                break;
            case CHECKING:
                Steps.note(status, "Đang kiểm tra phiên và CardID…", Steps.Tone.BLUE);
                b.scrollPrimary.setText("Đang kiểm tra…");
                break;
            case SENDING:
                Steps.note(status, "Đang ghi ảnh lên chip theo từng khối… Không rút thẻ.", Steps.Tone.BLUE);
                b.scrollPrimary.setText("Đang ghi…");
                break;
            case SUCCEEDED: {
                byte[] sent = write.written();
                if (read.state() == PhotoReadFlow.State.LOADED && sent != null) {
                    if (read.matches(sent)) Steps.success(status, "Đã ghi ảnh lên chip", "Đọc lại từ chip: khớp từng byte (" + sent.length + " B).");
                    else Steps.note(status, "Backend báo ghi xong nhưng ảnh đọc lại KHÁC ảnh đã gửi. Kiểm tra lại trước khi dùng.", Steps.Tone.AMBER);
                } else if (read.isBusy()) {
                    Steps.note(status, "Đã ghi ảnh. Đang đọc lại từ chip để đối chiếu…", Steps.Tone.BLUE);
                } else {
                    Steps.note(status, "Backend báo đã ghi ảnh nhưng chưa đọc lại được từ chip"
                            + (read.message() == null ? "." : " (" + read.message() + ")."), Steps.Tone.AMBER);
                }
                b.scrollPrimary.setText("Về Đầu đọc");
                break;
            }
            case UNKNOWN:
                Steps.note(status, m == null ? "Chưa thể xác định ảnh đã ghi xong hay chưa." : m, Steps.Tone.AMBER);
                b.scrollPrimary.setText("Về Đầu đọc");
                break;
            default:
                Steps.note(status, m == null ? "Không thể ghi ảnh." : m, Steps.Tone.RED);
                b.scrollPrimary.setText("Về Đầu đọc");
        }
    }

    @Override
    public void onDestroyView() {
        SecureScreen.release(getActivity());
        super.onDestroyView();
        b = null;
    }
}
