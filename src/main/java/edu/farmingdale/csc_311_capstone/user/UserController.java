package edu.farmingdale.csc_311_capstone.user;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
public class UserController {

    record RegisterRequest(String username, String password, String displayName) { }
    record LoginRequest(String username, String password) { }
    record UpdateRequest(String displayName) { }

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/register")
    public User register(@RequestBody RegisterRequest req) {
        return userService.register(req.username(), req.password(), req.displayName());
    }

    @PostMapping("/login")
    public User login(@RequestBody LoginRequest req) {
        return userService.login(req.username(), req.password());
    }

    @GetMapping("/{id}")
    public User get(@PathVariable Long id) {
        return userService.findById(id);
    }

    @PutMapping("/{id}")
    public User update(@PathVariable Long id, @RequestBody UpdateRequest req) {
        return userService.updateDisplayName(id, req.displayName());
    }
}
