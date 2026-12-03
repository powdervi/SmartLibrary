package com.smartlibrary.app.viewmodel;

import android.content.ContentResolver;
import android.net.Uri;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.smartlibrary.app.utils.PhotoCompressor;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Cắt + nén ảnh thẻ trên luồng nền; giữ kết quả qua vòng đời View. */
public class PhotoViewModel extends ViewModel {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final MutableLiveData<PhotoCompressor.Outcome> outcome = new MutableLiveData<>();
    private final MutableLiveData<Boolean> working = new MutableLiveData<>(false);

    public LiveData<PhotoCompressor.Outcome> outcome() { return outcome; }

    public LiveData<Boolean> working() { return working; }

    public void fromUri(ContentResolver cr, Uri uri) {
        working.setValue(true);
        worker.execute(() -> { outcome.postValue(PhotoCompressor.fromUri(cr, uri)); working.postValue(false); });
    }

    public void sample(boolean noisy) {
        working.setValue(true);
        worker.execute(() -> { outcome.postValue(PhotoCompressor.sample(noisy)); working.postValue(false); });
    }

    public void clear() { outcome.setValue(null); }

    @Override
    protected void onCleared() { worker.shutdownNow(); }
}
