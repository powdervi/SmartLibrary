package com.smartlibrary.app.navigation;

import androidx.navigation.NavArgument;
import androidx.navigation.NavDestination;

import com.smartlibrary.app.model.Role;
import com.smartlibrary.app.model.UserAccount;

/**
 * Kiểm soát truy cập theo vai trò. Mỗi destination khai báo đối số "access"
 * (PUBLIC | ANY | ADMIN | USER) trong nav_graph.xml.
 */
public final class RoleGuard {
    private RoleGuard() {}

    public static String access(NavDestination d) {
        NavArgument a = d.getArguments().get("access");
        Object v = a == null ? null : a.getDefaultValue();
        return v == null ? "ANY" : v.toString();
    }

    public static boolean canAccess(NavDestination d, UserAccount user) {
        String access = access(d);
        if ("PUBLIC".equals(access)) return true;
        if (user == null) return false;
        if ("ADMIN".equals(access)) return user.role == Role.ADMIN;
        if ("USER".equals(access)) return user.role == Role.USER;
        return true;
    }
}
