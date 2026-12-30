package com.storesync.common.security;

import com.storesync.user.Role;
import com.storesync.user.UserAuthSnapshot;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.Set;

@Getter
public class UserPrincipal implements UserDetails {

    private final Long id;
    private final String name;
    private final String email;
    private final String passwordHash;
    private final Role role;
    private final String phone;
    private final boolean active;
    private final int tokenVersion;
    private final Set<Long> warehouseIds;

    public UserPrincipal(UserAuthSnapshot snapshot) {
        this.id = snapshot.id();
        this.name = snapshot.name();
        this.email = snapshot.email();
        this.passwordHash = snapshot.passwordHash();
        this.role = snapshot.role();
        this.phone = snapshot.phone();
        this.active = snapshot.active();
        this.tokenVersion = snapshot.tokenVersion();
        this.warehouseIds = snapshot.warehouseIds();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }
}
