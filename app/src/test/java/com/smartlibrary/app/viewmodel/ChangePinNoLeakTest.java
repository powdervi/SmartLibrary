package com.smartlibrary.app.viewmodel;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * M3-PIN (test 11): quét mã nguồn luồng Đổi PIN — không log, không lưu PIN (SharedPreferences, Bundle/SavedState,
 * database, System.out). Bổ sung cho kiểm tra logcat/bộ nhớ app khi chạy thật.
 */
public class ChangePinNoLeakTest {
    private static final String[] FILES = {
            "viewmodel/ChangePinFlow.java", "viewmodel/ChangePinViewModel.java",
            "ui/admin/card/RemoteChangePinFragment.java", "network/dto/ChangePinBody.java",
            "network/dto/ChangePinResponse.java", "model/PinChange.java",
            "repository/CardPinChangeRepository.java", "repository/remote/RemoteCardPinRepository.java"};
    private static final String[] FORBIDDEN = {
            "android.util.Log", "Log.d(", "Log.i(", "Log.w(", "Log.e(", "Log.v(", "System.out", "System.err",
            "printStackTrace", "SharedPreferences", "putString(", "putCharArray(", "SavedStateHandle", "onSaveInstanceState",
            "SQLite", "Room", "Timber"};

    private static File root() {
        File f = new File("src/main/java/com/smartlibrary/app");
        if (!f.isDirectory()) f = new File("app/src/main/java/com/smartlibrary/app");
        return f;
    }

    @Test
    public void changePinSources_haveNoLoggingOrPersistence() throws Exception {
        for (String name : FILES) {
            File f = new File(root(), name);
            assertTrue("thiếu " + f, f.isFile());
            String src = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            for (String bad : FORBIDDEN) assertFalse(name + " chứa " + bad, src.contains(bad));
        }
    }

    @Test
    public void pinFields_notSavedNorAutofilled_screenSecured() throws Exception {
        String src = new String(Files.readAllBytes(new File(root(), "ui/admin/card/RemoteChangePinFragment.java").toPath()),
                StandardCharsets.UTF_8);
        assertTrue(src.contains("setSaveEnabled(false)"));
        assertTrue(src.contains("IMPORTANT_FOR_AUTOFILL_NO"));
        assertTrue(src.contains("SecureScreen.acquire"));
        assertTrue(src.contains("SecureScreen.release"));
        assertTrue(src.contains("TYPE_NUMBER_VARIATION_PASSWORD"));
    }
}
