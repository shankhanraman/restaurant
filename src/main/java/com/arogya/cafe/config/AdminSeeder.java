package com.arogya.cafe.config;

import com.arogya.cafe.entity.Role;
import com.arogya.cafe.entity.User;
import com.arogya.cafe.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@Slf4j
public class AdminSeeder {

    @ConfigurationProperties(prefix = "app.admin")
    public record AdminProperties(String email, String password, String displayName) {}

    @Bean
    ApplicationRunner seedAdmin(UserRepository users, PasswordEncoder encoder, AdminProperties props) {
        return args -> {
            if (users.existsByEmailIgnoreCase(props.email())) {
                return;
            }
            User admin = new User();
            admin.setEmail(props.email().toLowerCase());
            admin.setPasswordHash(encoder.encode(props.password()));
            admin.setDisplayName(props.displayName());
            admin.setRole(Role.ADMIN);
            admin.setActive(true);
            users.save(admin);
            log.info("Seeded ADMIN user {}", props.email());
        };
    }
}
