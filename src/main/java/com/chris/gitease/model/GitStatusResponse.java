package com.chris.gitease.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class GitStatusResponse {
    private boolean isGitRepository;
    private String message;
    private String projectId;
    private String currentBranch;
    private java.util.List<String> branches;
}
