import java.nio.file.Path;
import java.util.List;

public class GitStatus {
    private final Path repositoryRoot;
    private final String branch;
    private final List<GitFileStatus> files;
    public GitStatus(Path root,String branch,List<GitFileStatus> files){
        repositoryRoot = root;
        this.branch = branch;
        this.files = List.copyOf(files);
    }
    public Path getRepositoryRoot() {
        return repositoryRoot;
    }
    public String getBranch() {
        return branch;
    }
    public List<GitFileStatus> getFiles() {
        return files;
    }
}
