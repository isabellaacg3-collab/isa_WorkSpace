package git;

public class GitCommitFile {
    private final String status;
    private final String path;
    private final String originalPath;

    public GitCommitFile(String status,String path,String originalPath){
        this.status = status;
        this.path = path;
        this.originalPath = originalPath;
    }
    public String getStatus() {
        return status;
    }
    public String getPath() {
        return path;
    }
    public String getOriginalPath() {
        return originalPath;
    }
    public String getDisplayPath() {
        if(originalPath == null){
            return path;
        }
        return originalPath + " -> " + path;
    }
    @Override
    public String toString() {
        return getDisplayPath();
    }
}