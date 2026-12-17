package org.example.auth;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class AuthService {

    private final Map<String, UserAccount> user = new HashMap<>();

    public AuthService() {
        user.put("viewer", new UserAccount("viewer", "1234", Role.VIEWER));
        user.put("operator", new UserAccount("operator", "1234", Role.OPERATOR));
        user.put("dispatcher", new UserAccount("dispatcher", "1234", Role.DISPATCHER));
    }

    public Optional<UserAccount> authenticate(String username, String password) {
        if (username == null || password == null) {
            return Optional.empty();
        }

        UserAccount account = user.get(username.trim());
        if (account != null && account.verifyPassword(password.trim())) {
            return Optional.of(account);
        }
        return Optional.empty();
    }

    public boolean canView(Role role) {
        return role != null;
    }

    public boolean canModifyDelays(Role role) {
        return role == Role.OPERATOR || role == Role.DISPATCHER;
    }

    public boolean isDispatcher(Role role) {
        return role == Role.DISPATCHER;
    }
}
