package com.smartlibrary.app;

import android.os.Bundle;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.snackbar.Snackbar;
import com.smartlibrary.app.databinding.ActivityMainBinding;
import com.smartlibrary.app.model.Role;
import com.smartlibrary.app.model.UserAccount;
import com.smartlibrary.app.navigation.RoleGuard;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.utils.SessionManager;
import com.smartlibrary.app.utils.Ui;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Activity duy nhất; mọi màn hình là Fragment trong Navigation Component. */
public class MainActivity extends AppCompatActivity {
    private static final Set<Integer> STUDENT_TABS = new HashSet<>(Arrays.asList(
            R.id.studentHome, R.id.explore, R.id.myLoans, R.id.myCard, R.id.studentProfile));
    private static final Set<Integer> ADMIN_TABS = new HashSet<>(Arrays.asList(
            R.id.adminHome, R.id.reader, R.id.borrow, R.id.adminMore));
    /** Màn hình dùng dữ liệu Backend thật (Phase 1) hoặc không có dữ liệu nghiệp vụ — không gắn nhãn mô phỏng. */
    private static final Set<Integer> REAL_DATA = new HashSet<>(Arrays.asList(
            R.id.splash, R.id.login, R.id.patrons, R.id.patronDetail, R.id.patronForm, R.id.studentAccount, R.id.remoteChangePin, R.id.remoteUnblock, R.id.remoteCardProfile, R.id.remoteCardPhoto,
            R.id.studentProfile, R.id.adminProfile, R.id.settings));

    private ActivityMainBinding b;
    private NavController nav;
    private Role menuRole;
    private boolean syncingMenu;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        b = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        NavHostFragment host = (NavHostFragment) getSupportFragmentManager().findFragmentById(R.id.nav_host);
        nav = host.getNavController();
        b.bottomNav.setOnItemSelectedListener(item -> {
            if (syncingMenu) return true;
            View icon = b.bottomNav.findViewById(item.getItemId());
            if (icon != null) Ui.bounce(icon);
            openTab(item.getItemId());
            return true;
        });
        b.bottomNav.setOnItemReselectedListener(item -> nav.popBackStack(item.getItemId(), false));
        nav.addOnDestinationChangedListener((c, d, a) -> onDestination(d));
        // Backend từ chối phiên (401, ví dụ tài khoản vừa bị khóa) → về màn đăng nhập.
        SessionManager.get().setExpiryListener(() -> runOnUiThread(this::onSessionExpired));
        ViewCompat.setOnApplyWindowInsetsListener(b.getRoot(), (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            boolean imeOn = insets.isVisible(WindowInsetsCompat.Type.ime());
            boolean navOn = b.bottomNav.getVisibility() == View.VISIBLE;
            int bottom = imeOn ? ime.bottom : (navOn ? 0 : sys.bottom);
            v.setPadding(sys.left, sys.top, sys.right, bottom);
            return insets;
        });
    }

    @Override
    protected void onDestroy() {
        SessionManager.get().setExpiryListener(null);
        super.onDestroy();
    }

    private void onSessionExpired() {
        if (isFinishing() || isDestroyed()) return;
        new androidx.lifecycle.ViewModelProvider(this).get(com.smartlibrary.app.viewmodel.ReaderDeviceViewModel.class).dropLocalSession();
        nav.navigate(R.id.login, null, new NavOptions.Builder().setPopUpTo(R.id.nav_graph, true).build());
        Snackbar.make(b.getRoot(), R.string.session_expired, Snackbar.LENGTH_LONG).show();
    }

    private void openTab(int id) {
        NavDestination cur = nav.getCurrentDestination();
        if (cur != null && cur.getId() == id) return;
        int home = SessionManager.get().isAdmin() ? R.id.adminHome : R.id.studentHome;
        NavOptions o = new NavOptions.Builder().setLaunchSingleTop(true).setPopUpTo(home, id == home).build();
        nav.navigate(id, null, o);
    }

    private void onDestination(NavDestination d) {
        UserAccount user = SessionManager.get().user();
        if (!RoleGuard.canAccess(d, user)) {
            b.getRoot().post(() -> {
                if (user == null) {
                    nav.navigate(R.id.login, null, new NavOptions.Builder().setPopUpTo(R.id.nav_graph, true).build());
                } else {
                    nav.popBackStack();
                    Snackbar.make(b.getRoot(), "Bạn không có quyền truy cập chức năng này.", Snackbar.LENGTH_SHORT).show();
                }
            });
            return;
        }
        int id = d.getId();
        boolean isAdmin = user != null && user.role == Role.ADMIN;
        boolean tab = isAdmin ? ADMIN_TABS.contains(id) : STUDENT_TABS.contains(id);
        if (user != null && menuRole != user.role) {
            menuRole = user.role;
            b.bottomNav.getMenu().clear();
            b.bottomNav.inflateMenu(isAdmin ? R.menu.menu_admin : R.menu.menu_student);
            b.bottomNav.setItemIconTintList(getColorStateList(isAdmin ? R.color.nav_admin : R.color.nav_student));
            b.bottomNav.setItemTextColor(getColorStateList(isAdmin ? R.color.nav_admin : R.color.nav_student));
            b.bottomNav.setItemActiveIndicatorColor(getColorStateList(isAdmin ? R.color.sl_admin_pill : R.color.sl_green_soft));
        }
        b.bottomNav.setVisibility(tab && user != null ? View.VISIBLE : View.GONE);
        b.simBanner.setVisibility(RepositoryProvider.isMixedMode() && user != null && !REAL_DATA.contains(id)
                && !(id == R.id.reader && RepositoryProvider.isRemoteCardSession())
                && !(id == R.id.remoteIssueCard && com.smartlibrary.app.network.ApiConfig.REMOTE_CARD_ISSUE) ? View.VISIBLE : View.GONE);
        if (tab) {
            syncingMenu = true;
            if (b.bottomNav.getMenu().findItem(id) != null) b.bottomNav.setSelectedItemId(id);
            syncingMenu = false;
        }
        // Màu thanh trạng thái khớp thanh tiêu đề của vai trò
        boolean white = id == R.id.login;
        b.getRoot().setBackgroundColor(Ui.color(this, white ? R.color.sl_white : (isAdmin ? R.color.sl_admin : R.color.sl_green)));
        WindowCompat.getInsetsController(getWindow(), b.getRoot()).setAppearanceLightStatusBars(white);
        ViewCompat.requestApplyInsets(b.getRoot());
    }
}
