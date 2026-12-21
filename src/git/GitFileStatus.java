package git;

public class GitFileStatus {
    private final char indexStatus;
    private final char workTreeStatus;
    private final String filePath;
    private final String originalPath;
    public GitFileStatus(char indexStatus, char workTreeStatus, String filePath) {
        this(indexStatus, workTreeStatus, filePath, null);
    }
    public GitFileStatus(char indexStatus, char workTreeStatus, String filePath, String originalPath) {
        this.originalPath = originalPath;
        this.indexStatus = indexStatus;
        this.workTreeStatus = workTreeStatus;
        this.filePath = filePath;
    }
    public char getIndexStatus() {
        return indexStatus;
    }
    public char getWorkTreeStatus() {
        return workTreeStatus;
    }
    public String getFilePath() {
        return filePath;
    }
    public String getOriginalPath() {
        return originalPath;
    }
    public String getDisplayPath() {
        return originalPath == null ? filePath : originalPath + " → " + filePath;
    }
    public boolean isStaged() {
        return !isConflicted() && indexStatus != ' ' && indexStatus != '?';
    }
    public boolean canStage() {
        if (isConflicted()
                || originalPath != null
                || indexStatus == 'R'
                || workTreeStatus == 'R'
                || filePath.endsWith("/")) {
            return false;
        }
        return workTreeStatus == 'M'
                || workTreeStatus == 'D'
                || workTreeStatus == '?';
    }
    public boolean canUnstage() {
        if (isConflicted()
                || originalPath != null
                || indexStatus == 'R'
                || workTreeStatus == 'R'
                || filePath.endsWith("/")) {
            return false;
        }
        return indexStatus == 'A'
                || indexStatus == 'M'
                || indexStatus == 'D';
    }
    @Override
    public String toString() {
        return "[" + indexStatus + workTreeStatus + "] " + getDisplayPath();
    }
    public boolean isConflicted() {
        return indexStatus == 'U'
                || workTreeStatus == 'U'
                || (indexStatus == 'A' && workTreeStatus == 'A')
                || (indexStatus == 'D' && workTreeStatus == 'D');
    }
}
