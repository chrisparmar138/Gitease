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

import com.chris.gitease.model.CreateRepoRequest;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;
import org.eclipse.jgit.transport.PushResult;
import org.eclipse.jgit.lib.StoredConfig;
import org.eclipse.jgit.lib.Ref;
import java.util.List;
import java.util.stream.Collectors;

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
            return new GitStatusResponse(false, "Git is not present in this folder. Would you like to initialize a new Git repository?", projectId, null, null);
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
            String currentBranch = git.getRepository().getBranch();
            List<Ref> branchRefs = git.branchList().call();
            List<String> branches = branchRefs.stream()
                .map(ref -> ref.getName().replace("refs/heads/", ""))
                .collect(Collectors.toList());
            
            StringBuilder sb = new StringBuilder();
            sb.append("Git Repository Found.\n");
            sb.append("Added files: ").append(status.getAdded().size()).append("\n");
            sb.append("Modified files: ").append(status.getModified().size()).append("\n");
            sb.append("Untracked files: ").append(status.getUntracked().size()).append("\n");
            
            return new GitStatusResponse(true, sb.toString(), projectId, currentBranch, branches);
        }
    }

    public String createGithubRepo(CreateRepoRequest req, String accessToken) {
        RestTemplate restTemplate = new RestTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> body = new HashMap<>();
        body.put("name", req.getRepoName());
        if (req.getDescription() != null && !req.getDescription().isEmpty()) {
            body.put("description", req.getDescription());
        }
        body.put("private", req.isPrivate());

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    "https://api.github.com/user/repos", request, Map.class);
            return (String) response.getBody().get("clone_url");
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == 422) {
                throw new RuntimeException("A repository with this name already exists on your account. Please choose a different name.");
            }
            throw new RuntimeException("Failed to create GitHub repository: " + e.getResponseBodyAsString());
        } catch (Exception e) {
            throw new RuntimeException("Failed to create GitHub repository: " + e.getMessage());
        }
    }

    public String commitAndPush(String projectId, String commitMessage, String cloneUrl, String branchName, String accessToken) throws Exception {
        Path tempDir = Paths.get(System.getProperty("java.io.tmpdir"), projectId);
        File root = tempDir.toFile();
        if (!root.exists()) {
            throw new RuntimeException("Project files expired or not found. Please upload again.");
        }

        try (Git git = Git.init().setDirectory(root).call()) {
            git.add().addFilepattern(".").call();
            git.commit().setMessage(commitMessage).call();
            
            String currentBranch = git.getRepository().getBranch();
            if (branchName != null && !branchName.isEmpty() && !branchName.equals(currentBranch)) {
                git.branchRename().setNewName(branchName).call();
                currentBranch = branchName;
            }
            
            StoredConfig config = git.getRepository().getConfig();
            config.setString("remote", "origin", "url", cloneUrl);
            config.save();

            UsernamePasswordCredentialsProvider provider = new UsernamePasswordCredentialsProvider("oauth2", accessToken);
            Iterable<PushResult> results = git.push().setRemote("origin").add(currentBranch).setCredentialsProvider(provider).call();
            
            return "Successfully initialized, committed, and pushed to GitHub!";
        }
    }

    public String pushExistingRepo(String projectId, String commitMessage, String branchName, String accessToken) throws Exception {
        Path tempDir = Paths.get(System.getProperty("java.io.tmpdir"), projectId);
        File gitDir = findGitFolder(tempDir.toFile());
        
        if (gitDir == null || !gitDir.exists()) {
            throw new RuntimeException("Git repository not found in project.");
        }

        try (Git git = Git.open(gitDir.getParentFile())) {
            git.add().addFilepattern(".").call();
            git.commit().setMessage(commitMessage).call();
            
            String currentBranch = git.getRepository().getBranch();
            if (branchName != null && !branchName.isEmpty() && !branchName.equals(currentBranch)) {
                boolean branchExists = git.branchList().call().stream()
                        .anyMatch(ref -> ref.getName().equals("refs/heads/" + branchName));
                
                if (!branchExists) {
                    git.checkout().setCreateBranch(true).setName(branchName).call();
                } else {
                    git.checkout().setName(branchName).call();
                }
                currentBranch = branchName;
            }
            
            StoredConfig config = git.getRepository().getConfig();
            String remoteUrl = config.getString("remote", "origin", "url");
            if (remoteUrl != null && remoteUrl.startsWith("git@github.com:")) {
                remoteUrl = remoteUrl.replace("git@github.com:", "https://github.com/");
                config.setString("remote", "origin", "url", remoteUrl);
                config.save();
            }
            
            UsernamePasswordCredentialsProvider provider = new UsernamePasswordCredentialsProvider("oauth2", accessToken);

            try {
                git.pull()
                   .setRemote("origin")
                   .setRemoteBranchName(currentBranch)
                   .setRebase(true)
                   .setCredentialsProvider(provider)
                   .call();
            } catch (Exception e) {
                if (e.getMessage() != null && e.getMessage().toLowerCase().contains("conflict")) {
                    throw new RuntimeException("Merge conflict detected with remote repository. Please pull and resolve conflicts locally on your machine.");
                }
            }

            Iterable<PushResult> results = git.push()
                                              .setRemote("origin")
                                              .add(currentBranch)
                                              .setCredentialsProvider(provider)
                                              .call();
            
            return "Successfully pushed to GitHub branch: " + currentBranch;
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

    public byte[] zipGitFolder(String projectId) throws IOException {
        Path tempDir = Paths.get(System.getProperty("java.io.tmpdir"), projectId);
        File gitDir = new File(tempDir.toFile(), ".git");
        if (!gitDir.exists()) {
            throw new RuntimeException(".git folder not found");
        }

        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(baos)) {
            Path gitPath = gitDir.toPath();
            java.nio.file.Files.walk(gitPath)
                .filter(path -> !java.nio.file.Files.isDirectory(path))
                .forEach(path -> {
                    try {
                        String zipEntryName = ".git/" + gitPath.relativize(path).toString().replace("\\\\", "/");
                        zos.putNextEntry(new java.util.zip.ZipEntry(zipEntryName));
                        java.nio.file.Files.copy(path, zos);
                        zos.closeEntry();
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                });
        }
        return baos.toByteArray();
    }
}
