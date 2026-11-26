package com.smartlibrary.app.ui.auth;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.navigation.NavOptions;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentSplashBinding;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.utils.Ui;

/** Màn hình chờ: logo phóng to + giãn chữ (keyframes "logo"). */
public class SplashFragment extends BaseFragment {
    private FragmentSplashBinding b;

    @Override protected boolean topLevel() { return true; }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentSplashBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        android.widget.TextView logo = b.splashLogo;
        logo.setScaleX(0.86f); logo.setScaleY(0.86f); logo.setAlpha(0f);
        logo.setLetterSpacing(0.2f);
        logo.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(900)
                .setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0.8f, 0.2f, 1f))
                .setUpdateListener(a -> logo.setLetterSpacing(0.2f * (1 - a.getAnimatedFraction()))).start();
        Ui.slideIn(b.splashSub, 600);
        view.postDelayed(() -> { ready = true; proceed(); }, 1600);
    }

    private boolean ready;

    @Override
    public void onResume() {
        super.onResume();
        proceed();
    }

    /** Chỉ điều hướng khi Fragment đang hiển thị (tránh bị bỏ qua sau khi đã lưu trạng thái). */
    private void proceed() {
        if (!ready || !isResumed()) return;
        ready = false;
        nav().navigate(R.id.login, null, new NavOptions.Builder().setPopUpTo(R.id.splash, true).build());
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
