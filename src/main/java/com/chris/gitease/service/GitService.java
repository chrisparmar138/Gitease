package com.chris.gitease.service;

import com.chris.gitease.model.GitStatusResponse;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.Status;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;
import org.eclipse.jgit.transport.PushResult;
import org.eclipse.jgit.lib.StoredConfig;

@Service
public class GitService {

    public GitStatusResponse checkGitStatus(MultipartFile[] files) throws IOException, GitAPIException {
        // Create a temporary directory to store the uploaded project
        Path tempDir = Files.createTempDirectory("gitease-upload-" + UUID.randomUUID());
        String projectId = tempDir.getFileName().toString();

        for (MultipartFile file : files) {
            String filename = file.getOriginalFilename();
            if (filename == null || filename.isBlank()) {
                continue;
            }

            if (filename.toLowerCase().endsWith(".zip")) {
                extractZip(file.getInputStream(), tempDir.toFile());
            } else {
                Path filePath = tempDir.resolve(filename);
                // Ensure parent directories exist (e.g. for folder uploads)
                if (filePath.getParent() != null) {
                    Files.createDirectories(filePath.getParent());
                }
                file.transferTo(filePath.toFile());
            }
        }

        // Find the .git folder
        File gitDir = findGitFolder(tempDir.toFile());
        if (gitDir == null || !gitDir.exists()) {
            return new GitStatusResponse(false, "Git is not present in this folder. Would you like to initialize a new Git repository?", projectId);
        }

        // FIX: Web browsers do NOT upload empty directories. 
        // A newly initialized Git repository might have completely empty 'refs' or 'objects' folders.
        // If these are missing, JGit throws a RepositoryNotFoundException. We must manually recreate them.
        new File(gitDir, "objects").mkdirs();
        new File(gitDir, "refs/heads").mkdirs();
        new File(gitDir, "refs/tags").mkdirs();

        // Check the Git status using JGit
        try (Git git = Git.open(gitDir.getParentFile())) {
            Status status = git.status().call();
            
            StringBuilder sb = new StringBuilder();
            sb.append("Git Repository Found.\n");
            sb.append("Added files: ").append(status.getAdded().size()).append("\n");
            sb.append("Modified files: ").append(status.getModified().size()).append("\n");
            sb.append("Untracked files: ").append(status.getUntracked().size()).append("\n");
            
            return new GitStatusResponse(true, sb.toString(), projectId);
        }
    }

    public String createGithubRepo(String repoName, String accessToken) {
        RestTemplate restTemplate = new RestTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> body = new HashMap<>();
        body.put("name", repoName);

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    "https://api.github.com/user/repos", request, Map.class);
            return (String) response.getBody().get("clone_url");
        } catch (Exception e) {
            throw new RuntimeException("Failed to create GitHub repository: " + e.getMessage());
        }
    }

    public String commitAndPush(String projectId, String commitMessage, String cloneUrl, String accessToken) throws Exception {
        Path tempDir = Paths.get(System.getProperty("java.io.tmpdir"), projectId);
        File root = tempDir.toFile();
        if (!root.exists()) {
            throw new RuntimeException("Project files expired or not found. Please upload again.");
        }

        try (Git git = Git.init().setDirectory(root).call()) {
            git.add().addFilepattern(".").call();
            git.commit().setMessage(commitMessage).call();
            
            StoredConfig config = git.getRepository().getConfig();
            config.setString("remote", "origin", "url", cloneUrl);
            config.save();

            UsernamePasswordCredentialsProvider provider = new UsernamePasswordCredentialsProvider("oauth2", accessToken);
            Iterable<PushResult> results = git.push().setRemote("origin").setCredentialsProvider(provider).call();
            
            return "Successfully initialized, committed, and pushed to GitHub!";
        }
    }

    private void extractZip(InputStream zipStream, File targetDir) throws IOException {
        try (ZipInputStream zis = new ZipInputStream(zipStream)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                File outFile = new File(targetDir, entry.getName());
                if (entry.isDirectory()) {
                    outFile.mkdirs();
                } else {
                    File parent = outFile.getParentFile();
                    if (parent != null && !parent.exists()) {
                        parent.mkdirs();
                    }
                    try (FileOutputStream fos = new FileOutputStream(outFile)) {
                        zis.transferTo(fos);
                    }
                }
            }
        }
    }

    // Searches for the .git folder in the root or one level deep
    private File findGitFolder(File root) {
        File directGit = new File(root, ".git");
        if (directGit.exists()) {
            return directGit;
        }

        File[] children = root.listFiles(File::isDirectory);
        if (children != null) {
            for (File child : children) {
                File nestedGit = new File(child, ".git");
                if (nestedGit.exists()) {
                    return nestedGit;
                }
            }
        }
        return null;
    }
}
