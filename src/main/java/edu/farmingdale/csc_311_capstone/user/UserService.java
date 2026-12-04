package edu.farmingdale.csc_311_capstone.user;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserService {

    private final UserRepository users;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public UserService(UserRepository users) {
        this.users = users;
    }

    public User register(String username, String password, String displayName) {
        requireNotBlank(username, "Username");
        requireNotBlank(password, "Password");
        username = username.trim();
        if (users.existsByUsername(username)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already taken");
        }
        if (displayName == null || displayName.isBlank()) {
            displayName = username;
        }
        String hash = passwordEncoder.encode(password);
        return users.save(new User(username, hash, displayName.trim()));
    }

    public User login(String username, String password) {
        requireNotBlank(username, "Username");
        requireNotBlank(password, "Password");
        return users.findByUsername(username.trim())
                .filter(u -> passwordEncoder.matches(password, u.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong username or password"));
    }

    public User findById(Long id) {
        return users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    public User updateDisplayName(Long id, String displayName) {
        requireNotBlank(displayName, "Display name");
        User user = findById(id);
        user.setDisplayName(displayName.trim());
        return users.save(user);
    }

    private static void requireNotBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required");
        }
    }
}
