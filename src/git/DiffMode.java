package git;

public enum DiffMode {
    ALL("全部改动"),
    UNSTAGED("未暂存改动"),
    STAGED("已暂存改动");

    private final String displayName;
    DiffMode(String displayName) {
        this.displayName = displayName;
    }
    @Override
    public String toString() {
        return displayName;
    }
}
