package com.nyaysetu.backend.controller;

import com.nyaysetu.backend.dto.UserDto;
import com.nyaysetu.backend.model.User;
import com.nyaysetu.backend.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    @Autowired
    private UserService userService;

    @GetMapping
    public UserDto getCurrentUser(@AuthenticationPrincipal User user) {
        return userService.getUserDto(user);
    }

    @PostMapping("/sync")
    public UserDto syncUser(@AuthenticationPrincipal User user) {
        return getCurrentUser(user);
    }
}
