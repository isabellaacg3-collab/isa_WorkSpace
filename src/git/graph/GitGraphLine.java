package git.graph;

public class GitGraphLine {
    private final int fromColumn;
    private final int toColumn;
    public GitGraphLine(int fromColumn,int toColumn){
        this.fromColumn = fromColumn;
        this.toColumn = toColumn;
    }
    public int getFromColumn() {
        return fromColumn;
    }
    public int getToColumn() {
        return toColumn;
    }
}
