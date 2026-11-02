package com.luyenladau.domain.auth.service;

import com.luyenladau.domain.auth.entity.User;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.util.List;

public class AccountPrincipal extends org.springframework.security.core.userdetails.User {
    private final long sessionVersion;
    public AccountPrincipal(User user) {
        super(user.getEmail(), user.getPassword() == null ? "" : user.getPassword(), user.isEnabled(), true, true, true,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
        sessionVersion = user.getSessionVersion() == null ? 0L : user.getSessionVersion();
    }
    public long getSessionVersion() { return sessionVersion; }
}
