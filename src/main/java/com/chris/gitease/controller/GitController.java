package com.chris.gitease.controller;

import com.chris.gitease.service.GitService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/git")
public class GitController {

    private final GitService gitService;

    public GitController(GitService gitService) {
        this.gitService = gitService;
    }

    @PostMapping("/check-status")
    public ResponseEntity<String> checkStatus(@RequestParam("files") MultipartFile[] files) {
        try {
            if (files == null || files.length == 0) {
                return ResponseEntity.badRequest().body("No files uploaded.");
            }
            
            String statusMessage = gitService.checkGitStatus(files);
            return ResponseEntity.ok(statusMessage);
            
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Error checking Git status: " + e.getMessage());
        }
    }
}
