package com.session19_bai5.config;

import com.session19_bai5.entity.User;
import com.session19_bai5.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        if (userRepository.count() == 0) {
            User admin = new User(
                    "admin",
                    passwordEncoder.encode("admin123"),
                    "Nguyen Van Admin",
                    Set.of("ADMIN", "EMPLOYEE"),
                    true
            );
            userRepository.save(admin);

            User employee = new User(
                    "nhanvien01",
                    passwordEncoder.encode("nv123"),
                    "Tran Thi Nhan Vien",
                    Set.of("EMPLOYEE"),
                    true
            );
            userRepository.save(employee);

            User disabledUser = new User(
                    "nghiviec01",
                    passwordEncoder.encode("nv456"),
                    "Le Van Nghi Viec",
                    Set.of("EMPLOYEE"),
                    false
            );
            userRepository.save(disabledUser);
        }
    }
}
