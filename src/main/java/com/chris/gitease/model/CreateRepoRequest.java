package com.chris.gitease.model;

import lombok.Data;

@Data
public class CreateRepoRequest {
    private String projectId;
    private String repoName;
    private String description;
    private boolean isPrivate;
}
