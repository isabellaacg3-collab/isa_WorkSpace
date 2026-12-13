import javafx.concurrent.Task;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.control.*;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import java.nio.file.Path;
import javafx.beans.binding.Bindings;
import javafx.scene.layout.Priority;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;

public class GitPage extends BorderPane {
    private final Label repositoryLabel = new Label("仓库：未加载");
    private final Label branchLabel = new Label("分支：未加载");
    private final Button refreshButton = new Button("刷新");
    private final Button stageButton = new Button("暂存");
    private final Button unstageButton = new Button("取消暂存");
    private final TextField commitField = new TextField();
    private final Button previewButton = new Button("提交预览");
    private final Button commitButton = new Button("确认提交");
    private final ObservableList<GitFileStatus> allFiles = FXCollections.observableArrayList();
    private final FilteredList<GitFileStatus> visibleFiles = new FilteredList<>(allFiles);
    private final ListView<GitFileStatus> fileList = new ListView<>(visibleFiles);
    private final DiffView diffArea = new DiffView();
    private final HBox actions = new HBox(12);
    private final ComboBox<DiffMode> diffModeBox = new ComboBox<>();
    private DiffMode previousDiffMode = DiffMode.ALL;
    private Path workDir;
    private Path repositoryRoot;
    private final BooleanProperty noDirectory = new SimpleBooleanProperty(true);
    private final BooleanProperty writing = new SimpleBooleanProperty();
    private final BooleanProperty refreshing = new SimpleBooleanProperty();
    private final ObjectProperty<GitPageMode> pageMode = new SimpleObjectProperty<>(GitPageMode.BROWSE);
    private String previewTree;
    private Task<GitStatus> currentTask;
    private Task<String> currentDiffTask;
    public GitPage(){
        actions.getChildren().addAll(
                refreshButton,
                stageButton,
                unstageButton,
                branchLabel,
                new Label("差异模式："),
                diffModeBox,
                commitField,
                previewButton,
                commitButton
        );

        commitField.setPromptText("请输入提交信息");
        commitField.disableProperty().bind(writing);
        HBox.setHgrow(commitField, Priority.ALWAYS);
        previewButton.disableProperty().bind(
                Bindings.createBooleanBinding(() -> {
                            if (pageMode.get() == GitPageMode.COMMIT_PREVIEW) {
                                return writing.get() || refreshing.get();
                            }

                            return noDirectory.get()
                                    || writing.get()
                                    || refreshing.get()
                                    || commitField.getText().isBlank()
                                    || !canCommit();
                        }, pageMode, noDirectory, writing, refreshing,
                        commitField.textProperty(), allFiles)
        );
        commitButton.disableProperty().bind(
                Bindings.createBooleanBinding(() -> {
                            return pageMode.get() != GitPageMode.COMMIT_PREVIEW
                                    || noDirectory.get()
                                    || writing.get()
                                    || refreshing.get()
                                    || commitField.getText().isBlank()
                                    || !canCommit();
                        }, pageMode, noDirectory, writing, refreshing,
                        commitField.textProperty(), allFiles)
        );

        previewButton.textProperty().bind(
                Bindings.when(pageMode.isEqualTo(GitPageMode.BROWSE))
                        .then("提交预览")
                        .otherwise("退出预览")
        );

        setTop(repositoryLabel);
        fileList.setCellFactory(list -> new GitFileCell());
        diffModeBox.getItems().addAll(DiffMode.values());
        diffModeBox.setValue(DiffMode.ALL);
        diffModeBox.disableProperty().bind(
                pageMode.isEqualTo(GitPageMode.COMMIT_PREVIEW)
        );

        SplitPane splitPane = new SplitPane(fileList, diffArea);
        splitPane.setDividerPositions(0.3);

        setCenter(splitPane);
        fileList.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldValue, newValue) -> loadDiff());
        diffModeBox.valueProperty()
                .addListener((observable, oldValue, newValue) -> loadDiff());
        stageButton.disableProperty().bind(
                Bindings.createBooleanBinding(() -> {
                    GitFileStatus file =
                            fileList.getSelectionModel().getSelectedItem();

                    return writing.get()
                            || refreshing.get()
                            || pageMode.get() == GitPageMode.COMMIT_PREVIEW
                            || file == null
                            || !file.canStage();
                        }, writing, refreshing, pageMode,
                        fileList.getSelectionModel().selectedItemProperty())
        );
        unstageButton.disableProperty().bind(
                Bindings.createBooleanBinding(() -> {
                    GitFileStatus file =
                            fileList.getSelectionModel().getSelectedItem();

                    return writing.get()
                            || refreshing.get()
                            || pageMode.get() == GitPageMode.COMMIT_PREVIEW
                            || file == null
                            || !file.canUnstage();
                }, writing, refreshing, pageMode,
                        fileList.getSelectionModel().selectedItemProperty())
        );
        fileList.disableProperty().bind(writing.or(refreshing));
        refreshButton.disableProperty().bind(writing.or(refreshing).or(noDirectory));
        refreshButton.setOnAction(event -> refresh());
        stageButton.setOnAction(event -> changeStage(true));
        unstageButton.setOnAction(event -> changeStage(false));
        previewButton.setOnAction(event -> togglePreview());
        commitButton.setOnAction(event -> commit());
        pageMode.addListener((observable, oldMode, newMode) -> {
            if(newMode == GitPageMode.COMMIT_PREVIEW){
                previousDiffMode = diffModeBox.getValue();
                diffModeBox.setValue(DiffMode.STAGED);
                visibleFiles.setPredicate(file -> file.isStaged());
            }else{
                diffModeBox.setValue(previousDiffMode);
                visibleFiles.setPredicate(null);
            }
        });
    }
    public HBox getActions(){
        return actions;
    }
    public void setWorkDir(Path workDir){
        this.workDir = workDir;
        noDirectory.set(workDir == null);
        currentTask = null;
        refreshing.set(false);
        clearRepository();
        previewTree = null;
        pageMode.set(GitPageMode.BROWSE);
        commitField.clear();
        repositoryLabel.setText(workDir == null ? "当前工作区未绑定目录" : "当前目录：" + workDir);
    }
    private void clearRepository() {
        repositoryRoot = null;
        currentDiffTask = null;
        diffArea.clear();
        allFiles.clear();
        branchLabel.setText("分支：未加载");
    }
    private void refresh() {
        refresh(null);
    }
    private void refresh(String errorMessage) {
        if (workDir == null || refreshing.get() || writing.get()) {
            return;
        }

        Path currentDir = workDir;
        Task<GitStatus> task = new Task<>() {
            @Override
            protected GitStatus call()
                    throws Exception {
                return GitService.getStatus(currentDir);
            }
        };
        refreshing.set(true);
        clearRepository();
        currentTask = task;
        repositoryLabel.setText("正在查询...");

        task.setOnSucceeded(event -> {
            if (task != currentTask) {
                return;
            }
            refreshing.set(false);

            GitStatus status = task.getValue();

            if (status == null) {
                repositoryLabel.setText("未能识别 Git 仓库");
            } else {
                repositoryRoot = status.getRepositoryRoot();
                if (errorMessage != null) {
                    repositoryLabel.setText(errorMessage);
                } else {
                    repositoryLabel.setText("仓库：" + status.getRepositoryRoot());
                }
                branchLabel.setText("分支：" + status.getBranch());
                allFiles.setAll(status.getFiles());
            }
        });
        task.setOnFailed(event -> {
            if (task != currentTask) {
                return;
            }
            refreshing.set(false);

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
                if (selectedFile.getIndexStatus() == '?' && selectedFile.getWorkTreeStatus() == '?') {
                    if (mode == DiffMode.STAGED) {
                        return "该文件尚未暂存";
                    }

                    return GitService.getUntrackedDiff(
                            root, selectedFile.getFilePath()
                    );
                }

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
    private void changeStage(boolean stage) {
        GitFileStatus file = fileList.getSelectionModel().getSelectedItem();

        if (writing.get() || refreshing.get() || repositoryRoot == null || file == null
                || !(stage ? file.canStage() : file.canUnstage())) {
            return;
        }

        Path root = repositoryRoot;
        String filePath = file.getFilePath();
        Task<GitStatus> sourceTask = currentTask;

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                GitService.changeStage(root, filePath, file, stage);
                return null;
            }
        };
        writing.set(true);

        task.setOnSucceeded(event -> {
            writing.set(false);
            if (sourceTask == currentTask) {
                refresh();
            }
        });
        task.setOnFailed(event -> {
            writing.set(false);
            if (sourceTask == currentTask) {
                clearRepository();
                repositoryLabel.setText("操作失败：" + task.getException().getMessage());
            }
        });

        Thread thread = new Thread(task);
        thread.setDaemon(true);
        thread.start();
    }
    private boolean canCommit() {
        boolean hasStaged = false;

        for (GitFileStatus file : allFiles) {
            if (file.isConflicted()) {
                return false;
            }

            if (file.isStaged()) {
                hasStaged = true;
            }
        }

        return hasStaged;
    }
    private void commit(){
        if (writing.get() || refreshing.get() || repositoryRoot == null) {
            return;
        }

        Path root = repositoryRoot;
        String message = commitField.getText().strip();
        String expectedTree = previewTree;

        if (message.isEmpty() || !canCommit()) {
            return;
        }

        Task<GitStatus> sourceTask = currentTask;

        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                return GitService.commit(root, message,expectedTree);
            }
        };
        writing.set(true);

        task.setOnSucceeded(event -> {
            writing.set(false);

            if (sourceTask != currentTask) {
                return;
            }

            previewTree = null;
            pageMode.set(GitPageMode.BROWSE);
            commitField.clear();
            refresh();
        });
        task.setOnFailed(event -> {
            writing.set(false);

            if (sourceTask != currentTask) {
                return;
            }

            Throwable error = task.getException();
            previewTree = null;
            pageMode.set(GitPageMode.BROWSE);
            refresh("提交失败：" + error.getMessage());
        });

        Thread thread = new Thread(task);
        thread.setDaemon(true);
        thread.start();
    }
    private void enterPreview() {
        if (writing.get() || refreshing.get() || repositoryRoot == null) {
            return;
        }

        Path root = repositoryRoot;

        Task<GitStatus> sourceTask = currentTask;
        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                return GitService.getIndexTree(root);
            }
        };
        refreshing.set(true);

        task.setOnSucceeded(event -> {
            if (sourceTask != currentTask) {
                return;
            }

            refreshing.set(false);
            previewTree = task.getValue();
            pageMode.set(GitPageMode.COMMIT_PREVIEW);
        });
        task.setOnFailed(event -> {
            if (sourceTask != currentTask) {
                return;
            }

            refreshing.set(false);

            Throwable error = task.getException();
            repositoryLabel.setText("获取提交预览失败：" + error.getMessage());
        });

        Thread thread = new Thread(task);
        thread.setDaemon(true);
        thread.start();
    }
    private void togglePreview() {
        if (pageMode.get() == GitPageMode.BROWSE) {
            enterPreview();
        } else {
            pageMode.set(GitPageMode.BROWSE);
            previewTree = null;
        }
    }
}
