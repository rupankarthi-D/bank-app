package com.example.bank.security;

import com.example.bank.jpa.entity.UserEntity;
import com.example.bank.jpa.repository.UserJpaRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class BankUserDetailsService implements UserDetailsService {

    private final UserJpaRepository users;

    public BankUserDetailsService(UserJpaRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        UserEntity u = users.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + email));
        String role = (u.getRole() == null || u.getRole().isBlank()) ? "CUSTOMER" : u.getRole();
        return User.withUsername(u.getEmail())
                .password(u.getPasswordHash() == null ? "" : u.getPasswordHash())
                .roles(role) // -> ROLE_ADMIN / ROLE_TELLER / ROLE_CUSTOMER
                .build();
    }
}
