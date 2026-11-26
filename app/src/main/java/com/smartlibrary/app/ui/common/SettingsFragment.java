package com.smartlibrary.app.ui.common;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Dialogs;
import com.smartlibrary.app.ui.components.MenuRows;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Ui;

/** Cài đặt + điều khiển Chế độ Demo + thông tin kiến trúc hệ thống. */
public class SettingsFragment extends BaseFragment {
    private FragmentScrollBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        boolean admin = admin();
        TopBar.setup(b.bar, admin, "Cài đặt", 0, v -> back());
        LinearLayout p = b.scrollContent;
        Steps.note(p, "CHẾ ĐỘ DEMO — mọi dữ liệu là mô phỏng phản hồi REST từ Backend Spring Boot. Không có kết nối thẻ thông minh thật.", Steps.Tone.AMBER);
        Steps.section(p, "Mô phỏng");
        LinearLayout demo = MenuRows.group(p, 0);
        MenuRows.toggle(demo, "Mạng nhanh (giảm độ trễ mô phỏng)", RepositoryProvider.isFastNetwork(), !admin, RepositoryProvider::setFastNetwork);
        if (admin) {
            MenuRows.toggle(demo, "Mất phản hồi ở giao dịch ghi kế tiếp (→ chờ đối soát)", RepositoryProvider.isSimulateUnknown(), false,
                    on -> { RepositoryProvider.setSimulateUnknown(on); if (on) toast("Giao dịch ghi kế tiếp sẽ không nhận được phản hồi từ thẻ"); });
        }
        MenuRows.link(demo, R.drawable.ic_restart, "Đặt lại dữ liệu demo", !admin, v ->
                Dialogs.confirm(requireContext(), R.drawable.ic_restart, true, "Đặt lại dữ liệu demo?",
                        "Mọi giao dịch, thẻ phát hành và thay đổi trong phiên sẽ bị xoá và nạp lại dữ liệu mẫu ban đầu.", "Đặt lại", null, r -> {
                            RepositoryProvider.resetDemoData();
                            device().reset();
                            toast("Đã đặt lại dữ liệu demo");
                        }));
        Steps.section(p, "Kiến trúc hệ thống");
        LinearLayout arch = Steps.infoCard(p, 0);
        Rows.add(arch, "Ứng dụng", "Android (Java + XML, MVVM)");
        Rows.add(arch, "Giao tiếp", "REST / JSON (Retrofit)");
        Rows.add(arch, "Máy chủ", "Spring Boot + MySQL");
        Rows.add(arch, "Thẻ", "CardGateway → APDU → Java Card");
        Rows.add(arch, "Nguồn dữ liệu hiện tại", "Mock Repository", R.color.sl_amber, false);
        Steps.note(p, "Ứng dụng Android không giao tiếp trực tiếp với thẻ và không tạo/phân tích APDU. Mọi thao tác thẻ do Backend điều phối.", Steps.Tone.GRAY);
        LinearLayout ver = Steps.infoCard(p, 14);
        Rows.add(ver, "Phiên bản", "1.0-demo");
        Ui.stagger(p, 0);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
