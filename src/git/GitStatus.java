package git;

import java.nio.file.Path;
import java.util.List;

public class GitStatus {
    private final GitRepositoryResult repositoryResult;
    private final String branch;
    private final List<GitFileStatus> files;
    public GitStatus(GitRepositoryResult result,String branch,List<GitFileStatus> files){
        repositoryResult = result;
        this.branch = branch;
        this.files = List.copyOf(files);
    }
    public GitRepositoryResult getRepositoryResult() {
        return repositoryResult;
    }
    public Path getRepositoryRoot() {
        return repositoryResult.getRepositoryRoot();
    }
    public String getBranch() {
        return branch;
    }
    public List<GitFileStatus> getFiles() {
        return files;
    }
}
