package git;

import java.nio.file.Path;

public class GitRepositoryResult {
    private final GitRepositoryState state;
    private final Path repositoryRoot;
    private final String message;
    public GitRepositoryResult(GitRepositoryState state,Path root,String message){
        this.state = state;
        repositoryRoot = root;
        this.message = message;
    }
    public GitRepositoryState getState() {
        return state;
    }
    public Path getRepositoryRoot() {
        return repositoryRoot;
    }
    public String getMessage() {
        return message;
    }
    public boolean isReady(){
        return state == GitRepositoryState.READY;
    }
}