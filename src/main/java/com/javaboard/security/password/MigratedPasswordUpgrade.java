package com.javaboard.security.password;

import com.javaboard.repository.member.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsPasswordService;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores the bcrypt hash that replaces a moved member's old hash on their first successful sign-in
 * ({@link MigratedPasswordEncoder#upgradeEncoding}). The account is read again so the signed-in principal carries the
 * new hash (the session guard compares it).
 */
@Service
public class MigratedPasswordUpgrade implements UserDetailsPasswordService {

    private final UserRepository users;
    private final UserDetailsService userDetails;

    public MigratedPasswordUpgrade(UserRepository users, UserDetailsService userDetails) {
        this.users = users;
        this.userDetails = userDetails;
    }

    @Override
    @Transactional
    public UserDetails updatePassword(UserDetails user, String newPassword) {
        users.updatePasswordHash(user.getUsername(), newPassword);
        return userDetails.loadUserByUsername(user.getUsername());
    }
}
