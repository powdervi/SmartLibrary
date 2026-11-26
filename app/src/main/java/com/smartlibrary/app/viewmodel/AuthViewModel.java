package com.smartlibrary.app.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.Role;
import com.smartlibrary.app.model.UserAccount;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.utils.Event;

public class AuthViewModel extends BaseViewModel {
    private final MutableLiveData<Event<Result<UserAccount>>> login = new MutableLiveData<>();

    public LiveData<Event<Result<UserAccount>>> login() { return login; }

    public void login(String id, String password, Role role) {
        action(login, cb -> RepositoryProvider.auth().login(id, password, role, cb));
    }

    public void logout() { RepositoryProvider.auth().logout(); }
}
