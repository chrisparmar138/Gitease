package com.chris.gitease.model;

import lombok.Data;

@Data
public class CommitAndPushRequest {
    private String projectId;
    private String commitMessage;
    private String cloneUrl;
    private String branchName;
}
