public class GitFileStatus {
    private final char indexStatus;
    private final char workTreeStatus;
    private final String filePath;
    public GitFileStatus(char indexStatus,char workTreeStatus,String filePath){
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
    @Override
    public String toString() {
        return "[" + indexStatus + workTreeStatus + "] " + filePath;
    }
}
