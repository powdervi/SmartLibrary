package com.smartlibrary.app.viewmodel;

import androidx.lifecycle.MutableLiveData;

import com.smartlibrary.app.model.DashboardStats;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.repository.RepositoryProvider;

import java.util.List;

/** Nạp tiền và thanh toán phạt — hai thao tác riêng biệt. */
public class WalletViewModel extends BaseViewModel {
    public final MutableLiveData<Result<DashboardStats>> stats = new MutableLiveData<>();
    public final MutableLiveData<Result<List<SmartCard>>> cards = new MutableLiveData<>();

    public void overview() {
        load(stats, cb -> RepositoryProvider.transactions().stats(cb));
        load(cards, cb -> RepositoryProvider.cards().list(null, "all", cb));
    }

    public void topUp(String cardId, long amount, String token) { write(cb -> RepositoryProvider.wallet().topUp(cardId, amount, token, cb)); }

    public void payFine(String cardId, long amount, String token) { write(cb -> RepositoryProvider.wallet().payFine(cardId, amount, token, cb)); }
}
