package com.smartlibrary.app.ui.components;

import com.smartlibrary.app.R;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.TxType;
import com.smartlibrary.app.utils.Fmt;

/** Biểu tượng + định dạng số tiền theo loại giao dịch. */
public final class TxStyle {
    private TxStyle() {}

    public static int icon(TxType t) {
        switch (t) {
            case BORROW: return R.drawable.ic_book;
            case RETURN: return R.drawable.ic_assignment_return;
            case TOP_UP: return R.drawable.ic_wallet;
            case PAY_FINE: return R.drawable.ic_receipt;
            case ISSUE: return R.drawable.ic_card;
            case CHANGE_PIN: return R.drawable.ic_key;
            case UNBLOCK: return R.drawable.ic_lock_open;
            case RENEW: return R.drawable.ic_renew;
            case REVOKE: return R.drawable.ic_block;
            case PHOTO: return R.drawable.ic_camera;
            default: return R.drawable.ic_edit;
        }
    }

    public static String amount(LibraryTransaction t) {
        long s = t.signedAmount();
        if (t.type == TxType.RETURN && t.fine == 0) return "0đ";
        return s == 0 ? "—" : Fmt.signedMoney(s);
    }

    public static int amountColor(LibraryTransaction t) {
        long s = t.signedAmount();
        if (s > 0) return R.color.sl_green_text;
        if (s < 0) return R.color.sl_red;
        return R.color.sl_navy;
    }
}
