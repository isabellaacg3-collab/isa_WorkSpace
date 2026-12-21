package test;

import git.GitCommit;
import git.GitFileStatus;
import git.GitService;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public class GitTest {
    public static void main(String[] args) throws IOException , InterruptedException{
        Path workDir = Path.of(System.getProperty("user.dir"));
        System.out.println(GitService.getCurrentBranch(workDir));

        List<GitFileStatus> files = GitService.getFileStatuses(workDir);
        for(GitFileStatus file : files){
            System.out.println(file.getWorkTreeStatus());
        }
        System.out.println("改动记录数量：" + files.size());

        List<GitCommit> commits = GitService.getCommitHistory(workDir);
        for (GitCommit commit : commits) {
            System.out.println(commit.getHash());
            System.out.println(commit.getAuthor());
            System.out.println(commit.getDate());
            System.out.println(commit.getSubject());
            System.out.println(commit.getParents());
            System.out.println(commit.getRefs());
            System.out.println("--------------------");
        }
    }
}
