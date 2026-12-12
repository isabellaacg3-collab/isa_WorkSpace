import javafx.concurrent.Task;
import javafx.scene.control.*;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import java.nio.file.Path;

public class GitPage extends BorderPane {
    private final Label repositoryLabel = new Label("仓库：未加载");
    private final Label branchLabel = new Label("分支：未加载");
    private final Button refreshButton = new Button("刷新");
    private final ListView<GitFileStatus> fileList = new ListView<>();
    private final DiffView diffArea = new DiffView();
    private final HBox actions = new HBox(12);
    private final ComboBox<DiffMode> diffModeBox = new ComboBox<>();
    private Path workDir;
    private Path repositoryRoot;
    private Task<GitStatus> currentTask;
    private Task<String> currentDiffTask;
    public GitPage(){
        actions.getChildren().addAll(
                refreshButton,
                branchLabel,
                new Label("差异模式："),
                diffModeBox
        );

        setTop(repositoryLabel);
        fileList.setCellFactory(list -> new GitFileCell());
        diffModeBox.getItems().addAll(DiffMode.values());
        diffModeBox.setValue(DiffMode.ALL);

        SplitPane splitPane = new SplitPane(fileList, diffArea);
        splitPane.setDividerPositions(0.3);

        setCenter(splitPane);
        fileList.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldValue, newValue) -> loadDiff());
        diffModeBox.valueProperty()
                .addListener((observable, oldValue, newValue) -> loadDiff());
        refreshButton.setOnAction(event -> refresh());
    }
    public HBox getActions(){
        return actions;
    }
    public void setWorkDir(Path workDir){
        this.workDir = workDir;
        repositoryRoot = null;
        currentDiffTask = null;
        diffArea.clear();
        currentTask = null;
        fileList.getItems().clear();
        branchLabel.setText("分支：未加载");

        if (workDir == null) {
            repositoryLabel.setText("当前工作区未绑定目录");
            refreshButton.setDisable(true);
        } else {
            repositoryLabel.setText("当前目录:" + workDir);
            refreshButton.setDisable(false);
        }
    }
    private void refresh() {
        if (workDir == null) {
            return;
        }

        Path currentDir = workDir;
        Task<GitStatus> task = new Task<>() {
            @Override
            protected GitStatus call() throws Exception {
                return GitService.getStatus(currentDir);
            }
        };
        repositoryRoot = null;
        currentDiffTask = null;
        diffArea.clear();
        currentTask = task;
        refreshButton.setDisable(true);
        repositoryLabel.setText("正在查询...");
        task.setOnSucceeded(event -> {
            if (task != currentTask) {
                return;
            }
            refreshButton.setDisable(false);

            GitStatus status = task.getValue();

            if (status == null) {
                repositoryLabel.setText("未能识别 Git 仓库");
                branchLabel.setText("分支：未加载");
                fileList.getItems().clear();
            } else {
                repositoryRoot = status.getRepositoryRoot();
                repositoryLabel.setText("仓库：" + status.getRepositoryRoot());
                branchLabel.setText("分支：" + status.getBranch());
                fileList.getItems().setAll(status.getFiles());
            }
        });
        task.setOnFailed(event -> {
            if (task != currentTask) {
                return;
            }
            refreshButton.setDisable(false);

            Throwable error = task.getException();
            repositoryLabel.setText("查询失败：" + error.getMessage());
        });

        Thread thread = new Thread(task);
        thread.setDaemon(true);
        thread.start();
    }
    private void loadDiff() {
        currentDiffTask = null;

        GitFileStatus selectedFile = fileList.getSelectionModel().getSelectedItem();
        DiffMode mode = diffModeBox.getValue();
        if (repositoryRoot == null || selectedFile == null || mode == null) {
            diffArea.clear();
            return;
        }

        Path root = repositoryRoot;
        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                return GitService.getDiff(
                        root,
                        selectedFile.getFilePath(),
                        mode
                );
            }
        };
        currentDiffTask = task;
        diffArea.setText("正在加载差异...");

        task.setOnSucceeded(event -> {
            if (task != currentDiffTask) {
                return;
            }

            String diff = task.getValue();

            if (diff.isBlank()) {
                diffArea.setText("当前模式下没有可显示的差异");
            } else {
                diffArea.setText(diff);
            }
        });
        task.setOnFailed(event -> {
            if (task != currentDiffTask) {
                return;
            }

            Throwable error = task.getException();
            diffArea.setText("差异查询失败：" + error.getMessage());
        });

        Thread thread = new Thread(task);
        thread.setDaemon(true);
        thread.start();
    }
}