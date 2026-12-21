package git.ui;

import git.GitCommit;
import git.GitCommitFile;
import git.GitService;
import git.graph.GitGraphCell;
import git.graph.GitGraphLayout;
import git.graph.GitGraphLine;
import git.graph.GitGraphRow;

import javafx.scene.control.*;
import javafx.scene.layout.BorderPane;
import java.nio.file.Path;
import javafx.concurrent.Task;
import java.util.List;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.layout.HBox;

public class GitHistoryPage extends BorderPane {
    private Path workDir;
    private Task<List<GitGraphRow>> currentTask;
    private Task<List<GitCommitFile>> currentFileTask;
    private Task<String> currentDiffTask;
    private boolean showingDiff = false;

    private final TableView<GitGraphRow> historyList = new TableView<>();
    private final TableColumn<GitGraphRow, GitGraphRow> graphColumn = new TableColumn<>("图谱");
    private final TableColumn<GitGraphRow, String> hashColumn = new TableColumn<>("提交 ID");
    private final TableColumn<GitGraphRow, String> subjectColumn = new TableColumn<>("提交说明");
    private final TableColumn<GitGraphRow, String> authorColumn = new TableColumn<>("作者");
    private final TableColumn<GitGraphRow, String> dateColumn = new TableColumn<>("日期");
    private final HBox actions = new HBox(12);
    private final Button refreshButton = new Button("刷新历史");
    private final Button diffButton = new Button("查看历史 Diff");
    private final ListView<GitCommitFile> commitFileList = new ListView<>();
    private final DiffView diffView = new DiffView();
    private final SplitPane diffPane = new SplitPane();

    public GitHistoryPage() {
        actions.getChildren().addAll(refreshButton, diffButton);
        refreshButton.setDisable(true);
        diffButton.setDisable(true);
        refreshButton.setOnAction(event -> refreshHistory());
        diffButton.setOnAction(event -> toggleDiffView());
        historyList.getSelectionModel()
                .selectedItemProperty()
                .addListener((observable, oldValue, newValue) -> {
                    diffButton.setDisable(newValue == null);
                });
        commitFileList.getSelectionModel()
                .selectedItemProperty()
                .addListener((observable, oldValue, newValue) -> {
                    cancelDiff();

                    GitGraphRow selectedRow = historyList.getSelectionModel().getSelectedItem();
                    if(!showingDiff || selectedRow == null || newValue == null){
                        return;
                    }

                    loadCommitDiff(selectedRow.getCommit(),newValue);
                });
        diffPane.getItems().addAll(commitFileList, diffView);
        diffPane.setDividerPositions(0.3);

        historyList.setPlaceholder(new Label("请先绑定仓库"));
        historyList.getColumns().setAll(List.of(
                graphColumn,
                hashColumn,
                subjectColumn,
                authorColumn,
                dateColumn
        ));

        graphColumn.setPrefWidth(180);
        hashColumn.setPrefWidth(100);
        subjectColumn.setPrefWidth(450);
        authorColumn.setPrefWidth(120);
        dateColumn.setPrefWidth(180);

        graphColumn.setSortable(false);
        hashColumn.setSortable(false);
        subjectColumn.setSortable(false);
        authorColumn.setSortable(false);
        dateColumn.setSortable(false);

        subjectColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(data.getValue().getCommit().getSubject())
        );
        authorColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(data.getValue().getCommit().getAuthor())
        );
        dateColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(data.getValue().getCommit().getDate())
        );
        hashColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(data.getValue().getCommit().getHash().substring(0,7))
        );
        graphColumn.setCellValueFactory(data ->
                new ReadOnlyObjectWrapper<>(data.getValue())
        );
        graphColumn.setCellFactory(column -> new GitGraphCell());

        historyList.setFixedCellSize(40);
        setCenter(historyList);
    }
    public HBox getActions() {
        return actions;
    }
    private void cancelDiff() {
        if (currentDiffTask != null) {
            currentDiffTask.cancel();
            currentDiffTask = null;
        }
        diffView.clear();
    }

    private void returnToHistory() {
        showingDiff = false;
        if (currentFileTask != null) {
            currentFileTask.cancel();
            currentFileTask = null;
        }
        cancelDiff();
        commitFileList.getSelectionModel().clearSelection();
        commitFileList.getItems().clear();
        setCenter(historyList);
        diffButton.setText("查看历史 Diff");
        refreshButton.setDisable(workDir == null);
    }

    public void setWorkDir(Path workDir) {
        this.workDir = workDir;
        refreshHistory();
    }

    private void refreshHistory() {
        if (currentTask != null) {
            currentTask.cancel();
            currentTask = null;
        }
        returnToHistory();
        historyList.getSelectionModel().clearSelection();
        historyList.getItems().clear();
        diffButton.setDisable(true);
        if (workDir == null) {
            historyList.setPlaceholder(new Label("请先绑定仓库"));
            return;
        }
        historyList.setPlaceholder(new Label("正在读取历史……"));
        Path targetDir = workDir;
        Task<List<GitGraphRow>> task = new Task<>() {
            @Override
            protected List<GitGraphRow> call() throws Exception {
                List<GitCommit> commits = GitService.getCommitHistory(targetDir);
                return GitGraphLayout.build(commits);
            }
        };

        currentTask = task;
        task.setOnSucceeded(event -> {
            if (currentTask != task){
                return;
            }

            List<GitGraphRow> rows = task.getValue();
            int lanes = 1;
            for (GitGraphRow row : rows) {
                lanes = Math.max(lanes, row.getColumn() + 1);
                for (GitGraphLine line : row.getLines()) {
                    lanes = Math.max(lanes, line.getToColumn() + 1);
                }
            }
            graphColumn.setMinWidth(GitGraphCell.requiredWidth(lanes));
            historyList.setPlaceholder(new Label("暂无提交"));
            historyList.getItems().setAll(rows);
        });
        task.setOnFailed(event -> {
            if (currentTask != task) {
                return;
            }

            historyList.getItems().clear();
            historyList.setPlaceholder(new Label("历史读取失败：" + task.getException().getMessage()));
        });

        Thread thread = new Thread(task);
        thread.setDaemon(true);
        thread.start();
    }
    private void toggleDiffView() {
        if (showingDiff) {
            returnToHistory();
        } else {
            GitGraphRow selectedRow = historyList.getSelectionModel().getSelectedItem();
            if(selectedRow == null){
                return;
            }

            showingDiff = true;
            commitFileList.setPlaceholder(new Label("正在读取变更……"));
            setCenter(diffPane);
            diffButton.setText("返回");
            refreshButton.setDisable(true);
            loadCommitFiles(selectedRow.getCommit());
        }
    }
    private void loadCommitFiles(GitCommit commit) {
        Path targetDir = workDir;
        var task = new Task<List<GitCommitFile>>() {
            @Override
            protected List<GitCommitFile> call() throws Exception {
                return GitService.getCommitFiles(targetDir, commit);
            }
        };

        currentFileTask = task;
        task.setOnSucceeded(event -> {
            if (currentFileTask != task) {
                return;
            }

            commitFileList.setPlaceholder(new Label("该提交没有文件变更"));
            commitFileList.getItems().setAll(task.getValue());
        });
        task.setOnFailed(event -> {
            if (currentFileTask != task) {
                return;
            }

            commitFileList.getItems().clear();
            commitFileList.setPlaceholder(new Label("文件读取失败：" + task.getException().getMessage()));
        });

        Thread thread = new Thread(task);
        thread.setDaemon(true);
        thread.start();
    }
    private void loadCommitDiff(GitCommit commit, GitCommitFile file) {
        Path targetDir = workDir;
        var task = new Task<String>() {
            @Override
            protected  String call() throws Exception {
                return GitService.getCommitDiff(targetDir, commit, file);
            }
        };

        currentDiffTask = task;
        task.setOnSucceeded(event -> {
            if (currentDiffTask != task) {
                return;
            }

            diffView.setText(task.getValue());
        });
        task.setOnFailed(event -> {
            if (currentDiffTask != task) {
                return;
            }

            diffView.clear();
            diffView.setText("差异读取失败：" + task.getException().getMessage());
        });

        Thread thread = new Thread(task);
        thread.setDaemon(true);
        thread.start();
    }
}
