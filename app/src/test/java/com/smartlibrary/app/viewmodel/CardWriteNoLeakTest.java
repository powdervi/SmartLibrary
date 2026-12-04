package com.smartlibrary.app.viewmodel;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** M3 FINAL: quét mã nguồn UNBLOCK/SET_INFO/PHOTO — không log, không lưu PUK/PIN/ảnh chip ra bộ nhớ bền. */
public class CardWriteNoLeakTest {
    private static final String[] FILES = {
            "viewmodel/CardWriteFlow.java", "viewmodel/UnblockFlow.java", "viewmodel/ProfileWriteFlow.java",
            "viewmodel/PhotoWriteFlow.java", "viewmodel/PhotoReadFlow.java", "viewmodel/CardOpsViewModel.java",
            "ui/admin/card/RemoteUnblockFragment.java", "ui/admin/card/RemoteCardProfileFragment.java",
            "ui/admin/card/RemoteCardPhotoFragment.java", "network/dto/OneShotBody.java", "network/dto/CardWriteResponse.java",
            "model/CardWriteResult.java", "repository/CardDataRepository.java", "repository/remote/RemoteCardDataRepository.java"};
    private static final String[] FORBIDDEN = {
            "android.util.Log", "Log.d(", "Log.i(", "Log.w(", "Log.e(", "Log.v(", "System.out", "System.err",
            "printStackTrace", "SharedPreferences", "putString(", "putCharArray(", "putByteArray(", "SavedStateHandle",
            "onSaveInstanceState", "SQLite", "Room", "Timber", "FileOutputStream"};

    private static File root() {
        File f = new File("src/main/java/com/smartlibrary/app");
        if (!f.isDirectory()) f = new File("app/src/main/java/com/smartlibrary/app");
        return f;
    }

    private static String read(String name) throws Exception {
        File f = new File(root(), name);
        assertTrue("thiếu " + f, f.isFile());
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    @Test
    public void sources_haveNoLoggingOrPersistence() throws Exception {
        for (String name : FILES) {
            String src = read(name);
            for (String bad : FORBIDDEN) assertFalse(name + " chứa " + bad, src.contains(bad));
        }
    }

    @Test
    public void unblockScreen_secretFieldsHardened() throws Exception {
        String src = read("ui/admin/card/RemoteUnblockFragment.java");
        for (String need : new String[]{"setSaveEnabled(false)", "IMPORTANT_FOR_AUTOFILL_NO", "SecureScreen.acquire",
                "SecureScreen.release", "TYPE_NUMBER_VARIATION_PASSWORD", "setLongClickable(false)"}) {
            assertTrue(need, src.contains(need));
        }
        assertTrue(read("ui/admin/card/RemoteCardPhotoFragment.java").contains("SecureScreen.acquire"));
        assertTrue(read("ui/admin/card/RemoteCardProfileFragment.java").contains("SecureScreen.acquire"));
    }

    @Test
    public void remoteRedirects_neverUseMockForM3() throws Exception {
        assertTrue(read("ui/admin/card/PukFragment.java").contains("replace(R.id.remoteUnblock"));
        assertTrue(read("ui/admin/card/CardEditFragment.java").contains("R.id.remoteCardPhoto : R.id.remoteCardProfile"));
    }
}
