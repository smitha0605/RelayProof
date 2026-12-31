package com.relayproof.identity.security;

import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.repository.AppUserRepository;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final AppUserRepository appUserRepository;

    public CustomUserDetailsService(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) {

        AppUser user = appUserRepository
                .findByEmailIgnoreCase(username.trim())
                .orElseThrow(() ->
                        new UsernameNotFoundException("Invalid email or password")
                );

        return new CustomUserPrincipal(user);
    }
}