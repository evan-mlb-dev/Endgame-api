package com.endgame.endgameapi.controller;

import com.endgame.endgameapi.dto.AuthResponse;
import com.endgame.endgameapi.dto.UpdateUsernameRequest;
import com.endgame.endgameapi.model.User;
import com.endgame.endgameapi.security.JwtService;
import com.endgame.endgameapi.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/user")
public class UserController {

    private final UserService userService;
    private final JwtService jwtService;

    public UserController(UserService userService, JwtService jwtService) {
        this.userService = userService;
        this.jwtService = jwtService;
    }

    @PostMapping("/update-username")
    public ResponseEntity<?> updateUsername(@RequestBody UpdateUsernameRequest request,
                                            @AuthenticationPrincipal User currentUser) {
        try {
            User updatedUser = userService.updateUsername(currentUser.getId(), request.username());
            String token = jwtService.generateToken(updatedUser);
            return ResponseEntity.ok(new AuthResponse(token, updatedUser.getUsername(), "ROLE_" + updatedUser.getRole().name()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
