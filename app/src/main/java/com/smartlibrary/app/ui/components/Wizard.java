package com.smartlibrary.app.ui.components;

import android.view.View;
import android.view.animation.AnimationUtils;
import android.widget.LinearLayout;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentWizardBinding;
import com.smartlibrary.app.utils.Ui;

/**
 * Khung wizard nhiều bước: header xanh đậm với thanh phân đoạn, nội dung chuyển cảnh
 * trượt theo hướng tiến/lùi, thanh nút dưới cùng và lớp phủ "đang ghi lên thẻ".
 */
public class Wizard {
    private final FragmentWizardBinding b;
    private final String[] steps;
    private int step = -1;

    public Wizard(FragmentWizardBinding b, String title, String[] steps, View.OnClickListener back) {
        this.b = b;
        this.steps = steps;
        b.wzTitle.setText(title);
        b.wzBack.setOnClickListener(back);
        b.wzSegments.removeAllViews();
        Ui.show(b.wzSegments, steps.length > 1);
        for (int i = 0; i < steps.length; i++) {
            View seg = new View(b.getRoot().getContext());
            seg.setBackgroundResource(R.drawable.bg_segment);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(seg.getContext(), 4), 1f);
            if (i > 0) p.setMarginStart(Ui.dp(seg.getContext(), 5));
            b.wzSegments.addView(seg, p);
        }
    }

    public int step() { return step; }

    /** Hiển thị bước mới với hiệu ứng trượt; trả về khung nội dung đã được làm trống. */
    public LinearLayout show(int index) {
        boolean forward = index >= step;
        step = index;
        for (int i = 0; i < b.wzSegments.getChildCount(); i++) {
            View seg = b.wzSegments.getChildAt(i);
            seg.animate().alpha(i <= index ? 1f : 0.25f).setDuration(300).start();
        }
        b.wzCount.setText((index + 1) + "/" + steps.length);
        Ui.show(b.wzCount, steps.length > 1);
        b.wzStep.setText(steps.length > 1 ? "Bước " + (index + 1) + " · " + steps[index] : steps[index]);
        b.wzBack.setImageResource(index == 0 ? R.drawable.ic_close : R.drawable.ic_arrow_back);
        b.wzContent.removeAllViews();
        b.wzContent.startAnimation(AnimationUtils.loadAnimation(b.getRoot().getContext(),
                forward ? R.anim.step_in_right : R.anim.step_in_left));
        b.wzScroll.scrollTo(0, 0);
        secondary(null, null);
        return b.wzContent;
    }

    public void closeIcon() { b.wzBack.setImageResource(R.drawable.ic_close); }

    public void primary(String label, boolean enabled, View.OnClickListener l) {
        Ui.show(b.wzFooter, true);
        b.wzPrimary.setText(label);
        b.wzPrimary.setEnabled(enabled);
        b.wzPrimary.setOnClickListener(l);
    }

    public void enablePrimary(boolean enabled) { b.wzPrimary.setEnabled(enabled); }

    public void secondary(String label, View.OnClickListener l) {
        Ui.show(b.wzSecondary, label != null);
        if (label != null) {
            b.wzSecondary.setText(label);
            b.wzSecondary.setOnClickListener(l);
        }
    }

    public void processing(boolean on, String title, String sub) {
        if (on) {
            b.wzProc.procTitle.setText(title);
            b.wzProc.procSub.setText(sub);
            Ui.fadeIn(b.wzProc.getRoot());
        } else {
            b.wzProc.getRoot().setVisibility(View.GONE);
        }
    }

    /** Ô thông tin thẻ trong header (thẻ mini + tên + số dư/nợ). */
    public void headerCard(String name, String cardNo, String right) {
        Ui.show(b.wzCardBox, name != null);
        b.wzCardName.setText(name);
        b.wzCardNo.setText(cardNo);
        b.wzCardRight.setText(right);
    }
}
