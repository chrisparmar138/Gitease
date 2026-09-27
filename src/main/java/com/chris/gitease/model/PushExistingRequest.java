package com.chris.gitease.model;

import lombok.Data;

@Data
public class PushExistingRequest {
    private String projectId;
    private String commitMessage;
    private String branchName;
}
