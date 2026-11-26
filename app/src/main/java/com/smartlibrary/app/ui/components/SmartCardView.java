package com.smartlibrary.app.ui.components;

import android.animation.ValueAnimator;
import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ViewSmartCardBinding;
import com.smartlibrary.app.model.CardStatus;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;

/** Thẻ thư viện số (nền #1A4D40, chip vàng, ảnh 3×4) với phần chi tiết có thể mở rộng. */
public class SmartCardView extends FrameLayout {
    private final ViewSmartCardBinding b;
    private boolean expanded;

    public SmartCardView(Context c) { this(c, null); }

    public SmartCardView(Context c, @Nullable AttributeSet a) {
        super(c, a);
        b = ViewSmartCardBinding.inflate(LayoutInflater.from(c), this, true);
        b.cardDetails.setVisibility(GONE);
        b.cardChevron.setVisibility(GONE);
    }

    public void bind(SmartCard c) {
        b.cardName.setText(c.holderName == null ? "Thẻ trắng" : c.holderName);
        b.cardSid.setText(c.studentCode == null ? "Chưa cá nhân hóa" : "MSSV " + c.studentCode);
        b.cardNo.setText(c.cardNo);
        b.cardStatus.setText(c.status == CardStatus.ACTIVE ? "● Hoạt động" : c.status.label);
        int bg = c.status == CardStatus.ACTIVE ? R.color.sl_green
                : (c.status == CardStatus.PIN_BLOCKED || c.status == CardStatus.REVOKED || c.status == CardStatus.CANCELLED) ? R.color.sl_red : R.color.sl_amber;
        Ui.tint(b.cardStatus, Ui.color(getContext(), bg));
        b.cardExpiry.setText(c.expiresAt > 0 ? "HSD " + Fmt.date(c.expiresAt) : "");
        b.cardFaculty.setText(c.faculty == null ? "—" : c.faculty);
        b.cardCohort.setText(c.cohort == null ? "—" : c.cohort);
        b.cardIssued.setText(Fmt.date(c.issuedAt));
        b.cardSync.setText(c.lastSyncAt > 0 ? Fmt.shortDate(c.lastSyncAt) + " · " + Fmt.clock(c.lastSyncAt) : "—");
        loadPhoto(c.photoUri, c.initials());
    }

    public void loadPhoto(String uri, String initials) {
        b.cardInitials.setText(initials);
        if (uri != null) {
            b.cardInitials.setVisibility(GONE);
            Glide.with(this).load(uri).centerCrop().into(b.cardPhoto);
        } else {
            Glide.with(this).clear(b.cardPhoto);
            b.cardPhoto.setImageDrawable(null);
            b.cardInitials.setVisibility(VISIBLE);
        }
    }

    public void setSubtitle(String text) { b.cardSubtitle.setText(text); }

    /** Cho phép chạm để mở rộng/thu gọn (Digital Smart Card expand/collapse). */
    public void enableExpand() {
        b.cardChevron.setVisibility(VISIBLE);
        b.cardRoot.setOnClickListener(v -> setExpanded(!expanded, true));
    }

    public void setExpanded(boolean open, boolean animate) {
        expanded = open;
        b.cardChevron.animate().rotation(open ? 180 : 0).setDuration(animate ? 300 : 0).start();
        View d = b.cardDetails;
        if (!animate) { d.setVisibility(open ? VISIBLE : GONE); return; }
        d.measure(MeasureSpec.makeMeasureSpec(getWidth() == 0 ? Ui.dp(getContext(), 320) : getWidth(), MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int full = d.getMeasuredHeight();
        int from = open ? 0 : d.getHeight();
        int to = open ? full : 0;
        d.setVisibility(VISIBLE);
        ValueAnimator a = ValueAnimator.ofInt(from, to);
        a.setDuration(400);
        a.setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0.8f, 0.2f, 1f));
        a.addUpdateListener(an -> {
            ViewGroup.LayoutParams lp = d.getLayoutParams();
            lp.height = (int) an.getAnimatedValue();
            d.setLayoutParams(lp);
            d.setAlpha(open ? an.getAnimatedFraction() : 1 - an.getAnimatedFraction());
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                ViewGroup.LayoutParams lp = d.getLayoutParams();
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                d.setLayoutParams(lp);
                if (!open) d.setVisibility(GONE);
            }
        });
        a.start();
    }
}
