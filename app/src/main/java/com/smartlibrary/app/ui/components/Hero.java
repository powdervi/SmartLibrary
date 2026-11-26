package com.smartlibrary.app.ui.components;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.bumptech.glide.Glide;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ViewHeroBinding;

/** Header cong của các trang hồ sơ / số dư. */
public final class Hero {
    private Hero() {}

    public static ViewHeroBinding add(ViewGroup parent, boolean admin, String initials, String name, String sub) {
        ViewHeroBinding h = ViewHeroBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
        h.heroRoot.setBackgroundResource(admin ? R.drawable.bg_header_curve_admin : R.drawable.bg_header_curve_student);
        if (initials == null) h.heroAvatarBox.setVisibility(View.GONE);
        else h.heroInitials.setText(initials);
        h.heroName.setText(name);
        h.heroSub.setText(sub);
        h.heroSub.setVisibility(sub == null ? View.GONE : View.VISIBLE);
        return h;
    }

    public static void photo(ViewHeroBinding h, String uri) {
        if (uri == null) return;
        h.heroPhoto.setVisibility(View.VISIBLE);
        Glide.with(h.heroPhoto).load(uri).circleCrop().into(h.heroPhoto);
    }

    /** Header cong trơn để thẻ/ô thống kê chồng lên. */
    public static ViewHeroBinding plain(ViewGroup parent, boolean admin, int extraBottomDp) {
        ViewHeroBinding h = add(parent, admin, null, null, null);
        h.heroName.setVisibility(View.GONE);
        h.heroRoot.setPadding(0, 0, 0, (int) (extraBottomDp * parent.getResources().getDisplayMetrics().density));
        return h;
    }
}
