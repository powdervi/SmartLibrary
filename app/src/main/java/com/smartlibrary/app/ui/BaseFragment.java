package com.smartlibrary.app.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.transition.MaterialFadeThrough;
import com.google.android.material.transition.MaterialSharedAxis;
import com.smartlibrary.app.R;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.utils.SessionManager;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.ReaderDeviceViewModel;

/** Nền chung cho mọi màn hình: chuyển cảnh Material Motion, điều hướng, thông báo. */
public abstract class BaseFragment extends Fragment {
    /** Màn hình gốc của tab dùng Fade Through; màn hình con dùng Shared Axis X. */
    protected boolean topLevel() { return false; }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (topLevel()) {
            setEnterTransition(new MaterialFadeThrough());
            setExitTransition(new MaterialFadeThrough());
            setReenterTransition(new MaterialFadeThrough());
        } else {
            setEnterTransition(new MaterialSharedAxis(MaterialSharedAxis.X, true));
            setReturnTransition(new MaterialSharedAxis(MaterialSharedAxis.X, false));
            setExitTransition(new MaterialSharedAxis(MaterialSharedAxis.X, true));
            setReenterTransition(new MaterialSharedAxis(MaterialSharedAxis.X, false));
        }
    }

    protected NavController nav() { return NavHostFragment.findNavController(this); }

    protected void go(int dest) { go(dest, null); }

    protected void go(int dest, @Nullable Bundle args) {
        try { nav().navigate(dest, args); } catch (IllegalArgumentException | IllegalStateException ignored) { }
    }

    /** Thay thế màn hình hiện tại (ví dụ wizard → màn hình khác). */
    protected void replace(int dest, @Nullable Bundle args) {
        int cur = nav().getCurrentDestination() == null ? 0 : nav().getCurrentDestination().getId();
        try { nav().navigate(dest, args, new NavOptions.Builder().setPopUpTo(cur, true).build()); } catch (IllegalArgumentException ignored) { }
    }

    protected void back() {
        if (!nav().navigateUp()) requireActivity().finish();
    }

    protected void goHome() {
        int home = SessionManager.get().isAdmin() ? R.id.adminHome : R.id.studentHome;
        nav().navigate(home, null, new NavOptions.Builder().setPopUpTo(home, true).build());
    }

    /** Tải lại mỗi khi dữ liệu Backend (mock) thay đổi; chạy ngay lần đầu. */
    protected void observeData(Runnable reload) {
        RepositoryProvider.dataChanges().observe(getViewLifecycleOwner(), v -> reload.run());
    }

    protected ReaderDeviceViewModel device() {
        return new ViewModelProvider(requireActivity()).get(ReaderDeviceViewModel.class);
    }

    protected boolean admin() { return SessionManager.get().isAdmin(); }

    protected String arg(String key) { return getArguments() == null ? null : getArguments().getString(key); }

    public static Bundle args(String... kv) {
        Bundle b = new Bundle();
        for (int i = 0; i + 1 < kv.length; i += 2) b.putString(kv[i], kv[i + 1]);
        return b;
    }

    /** Toast tối có dấu tích như thiết kế. */
    protected void toast(String msg) { snack(msg, R.color.sl_toast); }

    protected void error(String msg) { snack(msg, R.color.sl_red_dark); }

    private void snack(String msg, int color) {
        View v = getView();
        if (v == null) return;
        Snackbar s = Snackbar.make(v, msg, Snackbar.LENGTH_LONG);
        s.setBackgroundTint(Ui.color(requireContext(), color));
        s.setTextColor(Ui.color(requireContext(), R.color.sl_white));
        TextView tv = s.getView().findViewById(com.google.android.material.R.id.snackbar_text);
        if (tv != null) tv.setMaxLines(4);
        s.show();
    }

    protected void logout() {
        device().reset(); // đóng Card Session khi credentials còn hiệu lực
        RepositoryProvider.auth().logout();
        nav().navigate(R.id.login, null, new NavOptions.Builder().setPopUpTo(R.id.nav_graph, true).build());
    }
}
