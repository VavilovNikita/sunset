package com.sunsetbeach.util;

import com.sunsetbeach.entity.UserEntity;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** How a member of staff is named on a screen, in a file or on paper: their name, or their email when the account has none. */
public final class UserNames {

    private UserNames() {}

    public static String of(UserEntity user) {
        if (user.getName() != null && !user.getName().isBlank()) {
            return user.getName().trim();
        }
        return user.getEmail() != null ? user.getEmail() : user.getId();
    }

    public static Map<String, String> byId(Collection<UserEntity> users) {
        Map<String, String> names = new HashMap<>();
        users.forEach(u -> names.put(u.getId(), of(u)));
        return names;
    }
}
