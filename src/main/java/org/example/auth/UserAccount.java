package org.example.auth;

public class UserAccount {
    private final String username;
    private final String password;
    private final Role role;

    public UserAccount(String username,String password,Role role){
        this.username = username;
        this.password = password;
        this.role = role;
    }

    public String getUsername() {
        return username;
    }

    public Role getRole() {
        return role;
    }

    public boolean verifyPassword(String rawPassword) {
        return password.equals(rawPassword);
    }
}
