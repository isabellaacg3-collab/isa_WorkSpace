import javafx.scene.control.ListView;
import javafx.scene.layout.BorderPane;
import java.nio.file.Path;
import javafx.concurrent.Task;
import java.util.List;

public class GitHistoryPage extends BorderPane {
    private final ListView<GitGraphRow> historyList = new ListView<>();
    private Path workDir;
    private Task<List<GitGraphRow>> currentTask;

    public GitHistoryPage() {
        historyList.setCellFactory(list -> new GitGraphCell());
        historyList.setFixedCellSize(40);
        setCenter(historyList);
    }
    public void setWorkDir(Path workDir) {
        this.workDir = workDir;
        currentTask = null;
        historyList.getItems().clear();
        if (workDir != null) {
            refreshHistory();
        }
    }
    private void refreshHistory() {
        Path targetDir = workDir;
        Task<List<GitGraphRow>> task = new Task<>() {
            @Override
            protected List<GitGraphRow> call() throws Exception {
                List<GitCommit> commits = GitService.getCommitHistory(targetDir);
                List<GitGraphRow> rows = GitGraphLayout.build(commits);
                return rows;
            }
        };
        currentTask = task;

        task.setOnSucceeded(event -> {
            if (currentTask != task){
                return;
            }

            List<GitGraphRow> rows = task.getValue();
            historyList.getItems().setAll(rows);
        });
        task.setOnFailed(event -> {
            if (currentTask != task) {
                return;
            }

            historyList.getItems().clear();
            System.out.println(task.getException().getMessage());
        });

        Thread thread = new Thread(task);
        thread.setDaemon(true);
        thread.start();
    }
}
