package com.smartlibrary.app.ui.admin.dashboard;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentAdminHomeBinding;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.databinding.ItemKpiBinding;
import com.smartlibrary.app.databinding.ItemQuickBinding;
import com.smartlibrary.app.model.DashboardStats;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Notice;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TxStyle;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.SessionManager;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.AdminHomeViewModel;
import com.smartlibrary.app.viewmodel.ReaderDeviceViewModel;

import java.util.List;

/** Tổng quan thủ thư: KPI, đầu đọc, thao tác nhanh, cảnh báo, giao dịch gần đây. */
public class AdminHomeFragment extends BaseFragment {
    private FragmentAdminHomeBinding b;
    private ItemKpiBinding kBorrow, kActive, kOverdue, kRecon;
    private boolean entered;

    @Override protected boolean topLevel() { return true; }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentAdminHomeBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        long now = System.currentTimeMillis();
        String name = SessionManager.get().user().displayName;
        b.ahDate.setText(Fmt.weekday(now));
        b.ahGreeting.setText(Fmt.greeting(now) + ", cô " + name.substring(name.lastIndexOf(' ') + 1));
        b.ahBell.setOnClickListener(v -> go(R.id.notifications));
        kBorrow = kpi("Lượt mượn hôm nay", R.drawable.ic_trending_up, R.color.sl_green_text, v -> go(R.id.activeLoans));
        kActive = kpi("Đang mượn", R.drawable.ic_book, R.color.sl_blue, v -> go(R.id.activeLoans));
        kOverdue = kpi("Quá hạn", R.drawable.ic_schedule, R.color.sl_amber, v -> go(R.id.activeLoans, args("filter", "overdue")));
        kRecon = kpi("Cần đối soát", R.drawable.ic_sync, R.color.sl_red, v -> go(R.id.recon));
        quick(R.drawable.ic_contactless, "Đầu đọc thẻ", v -> go(R.id.reader));
        quick(R.drawable.ic_swap, "Mượn sách", v -> go(R.id.borrow));
        quick(R.drawable.ic_assignment_return, "Trả sách", v -> go(R.id.returnBook));
        quick(R.drawable.ic_wallet, "Nạp tiền / Phạt", v -> go(R.id.finance));
        quick(R.drawable.ic_card, "Phát hành thẻ", v -> go(R.id.issueCard));
        quick(R.drawable.ic_groups, "Bạn đọc", v -> go(R.id.patrons));
        quick(R.drawable.ic_inventory, "Kho sách", v -> go(R.id.books));
        quick(R.drawable.ic_fact_check, "Đối soát", v -> go(R.id.recon));
        b.ahReader.setOnClickListener(v -> go(R.id.reader));
        b.ahTxAll.setOnClickListener(v -> go(R.id.txList));

        ReaderDeviceViewModel dev = device();
        dev.state().observe(getViewLifecycleOwner(), st -> bindReader(st, dev.card().getValue()));
        AdminHomeViewModel vm = new ViewModelProvider(this).get(AdminHomeViewModel.class);
        vm.stats.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) bindStats(r.data); });
        vm.notices.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) bindAlerts(r.data); });
        vm.recent.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) bindRecent(r.data); });
        observeData(vm::refresh);
    }

    private ItemKpiBinding kpi(String label, int icon, int color, View.OnClickListener l) {
        ItemKpiBinding k = ItemKpiBinding.inflate(getLayoutInflater(), b.ahKpis, true);
        k.kpiLabel.setText(label);
        k.kpiIcon.setImageResource(icon);
        k.kpiIcon.setImageTintList(ColorStateList.valueOf(Ui.color(requireContext(), color)));
        k.kpiSub.setTextColor(Ui.color(requireContext(), color));
        k.getRoot().setOnClickListener(l);
        return k;
    }

    private void quick(int icon, String label, View.OnClickListener l) {
        ItemQuickBinding q = ItemQuickBinding.inflate(getLayoutInflater(), b.ahQuick, true);
        q.qIcon.setImageResource(icon);
        q.qLabel.setText(label);
        q.getRoot().setOnClickListener(l);
    }

    private void bindStats(DashboardStats s) {
        kBorrow.kpiValue.setText(String.valueOf(s.borrowsToday));
        kBorrow.kpiSub.setText("Nạp hôm nay " + Fmt.money(s.topUpToday));
        kActive.kpiValue.setText(String.valueOf(s.activeLoans));
        kActive.kpiSub.setText("trên " + s.readers + " bạn đọc");
        kOverdue.kpiValue.setText(String.valueOf(s.overdueLoans));
        kOverdue.kpiSub.setText("cần nhắc trả");
        kRecon.kpiValue.setText(String.valueOf(s.reconOpen));
        kRecon.kpiSub.setText("giao dịch chưa chắc chắn");
        if (!entered) {
            entered = true;
            Ui.stagger(b.ahKpis, 60);
            Ui.stagger(b.ahQuick, 200);
        }
    }

    private void bindReader(ReaderDeviceViewModel.State st, SmartCard c) {
        int led;
        String line;
        switch (st) {
            case CONNECTED: led = R.color.sl_led_ok; line = "Đã kết nối · " + (c == null ? "" : c.holderName + " · " + c.cardNo); break;
            case CONNECTING: case INSERTING: case PLACING: led = R.color.sl_led_wait; line = "Đang kết nối thẻ…"; break;
            case ERROR: led = R.color.sl_led_err; line = "Lỗi kết nối thẻ — mở đầu đọc để thử lại"; break;
            default: led = R.color.sl_led_off; line = "READER-01 · Chưa có thẻ trong đầu đọc";
        }
        Ui.tint(b.ahLed, Ui.color(requireContext(), led));
        b.ahReaderLine.setText(line);
    }

    private void bindAlerts(List<Notice> list) {
        b.ahAlerts.removeAllViews();
        boolean unread = false;
        int n = 0;
        for (Notice no : list) {
            if (!no.read) unread = true;
            if (n++ >= 3) continue;
            ItemEntityBinding e = Steps.entity(b.ahAlerts);
            int color = "error".equals(no.level) ? R.color.sl_red : ("warning".equals(no.level) ? R.color.sl_amber : R.color.sl_blue);
            Entity.icon(e, "error".equals(no.level) ? R.drawable.ic_error : ("warning".equals(no.level) ? R.drawable.ic_schedule : R.drawable.ic_info), color, R.color.sl_white);
            Entity.text(e, no.title, no.body, false);
            e.entSub.setMaxLines(2);
            e.getRoot().setOnClickListener(v -> openNotice(no));
        }
        Ui.show(b.ahBellDot, unread);
    }

    private void openNotice(Notice n) {
        if (n.targetIssueId != null) go(R.id.reconDetail, args("id", n.targetIssueId));
        else if (n.targetCardId != null) go(R.id.cardDetail, args("id", n.targetCardId));
    }

    private void bindRecent(List<LibraryTransaction> list) {
        b.ahRecent.removeAllViews();
        for (int i = 0; i < Math.min(5, list.size()); i++) {
            LibraryTransaction t = list.get(i);
            ItemEntityBinding e = Steps.entity(b.ahRecent);
            Entity.icon(e, TxStyle.icon(t.type), R.color.sl_admin, R.color.sl_admin_soft);
            Entity.text(e, t.type.label + "  " + t.id, t.readerName + " · " + Fmt.time(t.time), false);
            Entity.amount(e, TxStyle.amount(t), TxStyle.amountColor(t), t.status.label,
                    t.status == com.smartlibrary.app.model.TxStatus.SUCCESS ? R.color.sl_green_text : R.color.sl_amber);
            e.getRoot().setOnClickListener(v -> go(R.id.txDetail, args("id", t.id)));
        }
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
