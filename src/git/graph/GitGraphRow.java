package git.graph;

import git.GitCommit;

import java.util.List;

public class GitGraphRow {
    private final GitCommit commit;
    private final int column;
    private final List<GitGraphLine> lines;
    public GitGraphRow(GitCommit commit,int column,List<GitGraphLine> lines){
        this.commit = commit;
        this.column = column;
        this.lines = List.copyOf(lines);
    }
    public GitCommit getCommit() {
        return commit;
    }
    public int getColumn() {
        return column;
    }
    public List<GitGraphLine> getLines() {
        return lines;
    }
}