package git.graph;

import git.GitCommit;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;

public class GitGraphLayout {
    public static List<GitGraphRow> build(List<GitCommit> commits) {
        List<GitGraphRow> rows = new ArrayList<>();
        List<String> lanes = new ArrayList<>();

        for (GitCommit commit : commits) {
            int column = lanes.indexOf(commit.getHash());
            if (column == -1){
                column = lanes.size();
                lanes.add(commit.getHash());
            }

            List<String> oldLanes = List.copyOf(lanes);
            List<GitGraphLine> lines = new ArrayList<>();
            List<String> parents = commit.getParents();
            if (!parents.isEmpty()){
                String firstParent = parents.get(0);
                int parentColumn = lanes.indexOf(firstParent);
                int insertColumn;
                if (parentColumn == -1) {
                    lanes.set(column, firstParent);
                    insertColumn = column + 1;
                } else {
                    lanes.remove(column);
                    insertColumn = column;
                }

                for (int i = 1; i < parents.size(); i++) {
                    String parent = parents.get(i);

                    if (!lanes.contains(parent)) {
                        lanes.add(insertColumn,parent);
                        insertColumn++;
                    }
                }
            } else {
                lanes.remove(column);
            }

            var positions = new HashMap<String, Integer>();
            for (int i = 0; i < lanes.size(); i++) {
                positions.put(lanes.get(i), i);
            }
            for (String parent : parents) {
                int targetColumn = positions.get(parent);
                lines.add(new GitGraphLine(column,targetColumn));
            }

            for (int i = 0; i < oldLanes.size(); i++) {
                if (i == column) {
                    continue;
                }

                String target = oldLanes.get(i);
                int newColumn = positions.get(target);
                if (newColumn != -1) {
                    lines.add(new GitGraphLine(i, newColumn));
                }
            }

            rows.add(new GitGraphRow(commit,column,lines));
        }

        return rows;
    }
}