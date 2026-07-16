package com.chris.gitease.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.Map;

@RestController
@RequestMapping("/api/user")
public class UserController {

    @GetMapping
    public Map<String, Object> getUser(@AuthenticationPrincipal OAuth2User principal) {
        if (principal == null) {
            return Collections.singletonMap("authenticated", false);
        }
        
        // Fetch the details provided by GitHub
        String username = principal.getAttribute("login"); // The GitHub username
        String name = principal.getAttribute("name");
        String avatarUrl = principal.getAttribute("avatar_url");

        return Map.of(
                "authenticated", true,
                "username", username != null ? username : "Unknown",
                "name", name != null ? name : username,
                "avatar_url", avatarUrl != null ? avatarUrl : ""
        );
    }
}
