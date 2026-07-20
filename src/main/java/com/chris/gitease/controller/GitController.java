package com.chris.gitease.controller;

import com.chris.gitease.model.CommitAndPushRequest;
import com.chris.gitease.model.CreateRepoRequest;
import com.chris.gitease.model.GitStatusResponse;
import com.chris.gitease.service.GitService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient;
import org.springframework.web.bind.annotation.*;
import java.util.Collections;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/git")
public class GitController {

    private final GitService gitService;

    public GitController(GitService gitService) {
        this.gitService = gitService;
    }

    @PostMapping("/check-status")
    public ResponseEntity<?> checkStatus(@RequestParam("files") MultipartFile[] files) {
        try {
            if (files == null || files.length == 0) {
                return ResponseEntity.badRequest().body("No files uploaded.");
            }
            
            GitStatusResponse statusResponse = gitService.checkGitStatus(files);
            return ResponseEntity.ok(statusResponse);
            
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Error checking Git status: " + e.getMessage());
        }
    }

    @PostMapping("/create-repo")
    public ResponseEntity<?> createRepo(@RequestBody CreateRepoRequest request, 
                                        @RegisteredOAuth2AuthorizedClient("github") OAuth2AuthorizedClient authorizedClient) {
        try {
            String accessToken = authorizedClient.getAccessToken().getTokenValue();
            String cloneUrl = gitService.createGithubRepo(request.getRepoName(), accessToken);
            return ResponseEntity.ok(Collections.singletonMap("cloneUrl", cloneUrl));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Failed to create repo: " + e.getMessage());
        }
    }

    @PostMapping("/commit-and-push")
    public ResponseEntity<?> commitAndPush(@RequestBody CommitAndPushRequest request, 
                                           @RegisteredOAuth2AuthorizedClient("github") OAuth2AuthorizedClient authorizedClient) {
        try {
            String accessToken = authorizedClient.getAccessToken().getTokenValue();
            String result = gitService.commitAndPush(request.getProjectId(), request.getCommitMessage(), request.getCloneUrl(), accessToken);
            return ResponseEntity.ok(Collections.singletonMap("message", result));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Failed to push: " + e.getMessage());
        }
    }
}
