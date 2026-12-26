package local;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.concurrent.Task;
import javafx.scene.layout.BorderPane;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.stage.FileChooser;

import java.util.List;
import java.io.File;
import java.nio.file.*;
import java.io.IOException;

public class LocalFilePage extends BorderPane {
    private enum EntryType {
        DIRECTORY,
        TEXT
    }

    private LocalDirectory directory;
    private Task<List<Path>> listing;
    private volatile long generation;

    private Task<Selection> selectionCheck;
    private Task<Void> currentImportTask;

    private final Label directoryLabel = new Label();
    private final Button backButton = new Button("返回上一级");
    private final ListView<Path> fileList = new ListView<>();
    private final HBox actions = new HBox(12);
    private final Button enterButton = new Button("进入");
    private final MenuItem newFolderItem = new MenuItem("文件夹");
    private final MenuItem newTextItem = new MenuItem("文本文档");
    private final MenuButton createButton = new MenuButton("新建", null, newFolderItem, newTextItem);
    private final Button deleteButton = new Button("删除");
    private final Button importButton = new Button("导入文件");

    public LocalFilePage() {
        actions.getChildren().addAll(enterButton,backButton,createButton,deleteButton,importButton);
        enterButton.setDisable(true);
        backButton.setDisable(true);
        createButton.setDisable(true);
        deleteButton.setDisable(true);
        importButton.setDisable(true);

        enterButton.setOnAction(event -> {
            Path selected = fileList.getSelectionModel().getSelectedItem();
            navigateTo(selected);
        });
        backButton.setOnAction(event -> {
            if(directory != null){
                navigateTo(directory.path.getParent());
            }
        });
        newFolderItem.setOnAction(event -> createEntry(EntryType.DIRECTORY));
        newTextItem.setOnAction(event -> createEntry(EntryType.TEXT));
        deleteButton.setOnAction(event -> deleteEntry());
        importButton.setOnAction(event -> importFile());

        fileList.getSelectionModel()
                .selectedItemProperty()
                .addListener((observable, oldValue, newValue) -> checkSelection(newValue));
        fileList.setCellFactory(list -> new ListCell<Path>() {
            @Override
            protected void updateItem(Path path, boolean empty) {
                super.updateItem(path, empty);
                if(empty || path == null){
                    setText(null);
                }else {
                    setText(path.getFileName().toString());
                }
            }
        });

        directoryLabel.setWrapText(true);
        directoryLabel.setMinWidth(0);
        setMinWidth(0);
        fileList.setMinWidth(0);
        setTop(directoryLabel);
        setCenter(fileList);
    }
    public HBox getActions() {
        return actions;
    }
    public ReadOnlyObjectProperty<Path> selectedPathProperty() {
        return fileList.getSelectionModel().selectedItemProperty();
    }
    public LocalDirectory currentDirectory() {
        return directory;
    }

    public boolean isImporting() {
        return currentImportTask != null;
    }

    public void setRootDirectory(Path root) {
        generation++;
        clearDirectory();
        directory = null;
        fileList.setDisable(isImporting());
        if (root == null) {
            directoryLabel.setText("当前工作区尚未绑定目录");
            return;
        }
        try {
            directory = new LocalDirectory(root);
            refreshDirectory();
        } catch (IOException e) {
            directoryLabel.setText("无法访问绑定目录：" + e.getMessage());
        }
    }

    private void clearDirectory() {
        if (listing != null) listing.cancel();
        listing = null;
        fileList.getSelectionModel().clearSelection();
        fileList.getItems().clear();
        enterButton.setDisable(true);
        backButton.setDisable(true);
        createButton.setDisable(true);
        deleteButton.setDisable(true);
        importButton.setDisable(true);
    }

    private void refreshDirectory() {
        clearDirectory();
        LocalDirectory target = directory;
        if (target == null) return;
        directoryLabel.setText(target.path.toString());
        var task = new Task<List<Path>>() {
            @Override
            protected List<Path> call() throws IOException {
                return target.list(target.path);
            }
        };
        listing = task;
        task.setOnSucceeded(event -> {
            if (listing != task) return;
            listing = null;
            fileList.getItems().setAll(task.getValue());
            backButton.setDisable(target.atRoot() || isImporting());
            createButton.setDisable(isImporting());
            importButton.setDisable(isImporting());
        });
        task.setOnFailed(event -> {
            if (listing != task) return;
            listing = null;
            backButton.setDisable(target.atRoot());
            directoryLabel.setText("无法读取目录：" + task.getException().getMessage());
        });
        Thread.startVirtualThread(task);
    }

    private void navigateTo(Path target) {
        if (directory == null || isImporting()) return;
        try {
            directory = directory.navigate(target);
            refreshDirectory();
        } catch (IOException e) {
            recover("无法进入目录：" + e.getMessage());
        }
    }

    private void recover(String message) {
        refreshDirectory();
        directoryLabel.setText(message);
    }

    private record Selection(boolean folder, boolean deletable) {}

    private void checkSelection(Path target) {
        if (selectionCheck != null) selectionCheck.cancel();
        selectionCheck = null;
        enterButton.setDisable(true);
        deleteButton.setDisable(true);
        LocalDirectory owner = directory;
        if (target == null || owner == null || isImporting()) return;
        var task = new Task<Selection>() {
            @Override
            protected Selection call() throws IOException {
                boolean folder = owner.entry(target).isDirectory();
                try {
                    owner.deletable(target);
                    return new Selection(folder, true);
                } catch (IOException e) {
                    return new Selection(folder, false);
                }
            }
        };
        selectionCheck = task;
        task.setOnSucceeded(event -> {
            if (selectionCheck != task || owner != directory) return;
            enterButton.setDisable(!task.getValue().folder());
            deleteButton.setDisable(!task.getValue().deletable());
        });
        Thread.startVirtualThread(task);
    }

    public void setEmptyMessage(String message) {
        directoryLabel.setText(message);
    }

    private void createEntry(EntryType type) {
        LocalDirectory owner = directory;
        if (owner == null || isImporting()) return;
        TextInputDialog dialog = new TextInputDialog();
        dialog.initOwner(getScene().getWindow());
        dialog.setTitle(type == EntryType.TEXT ? "新建文本文档" : "新建文件夹");
        dialog.setHeaderText(owner.path.toString());
        dialog.setContentText("请输入名称：");
        var result = dialog.showAndWait();
        if (result.isEmpty() || directory != owner) return;
        try {
            owner.create(result.get(), type == EntryType.TEXT);
            refreshDirectory();
        } catch (FileAlreadyExistsException e) {
            recover("已存在同名文件或文件夹");
        } catch (IOException | InvalidPathException e) {
            recover("创建失败：" + e.getMessage());
        }
    }

    private void deleteEntry() {
        LocalDirectory owner = directory;
        Path target = fileList.getSelectionModel().getSelectedItem();
        if (owner == null || target == null || isImporting()) return;
        try {
            var confirmed = owner.deletable(target);
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            alert.initOwner(getScene().getWindow());
            alert.setTitle("删除确认");
            alert.setHeaderText("永久删除磁盘上的" + (confirmed.isDirectory() ? "空文件夹" : "TXT 文件") + "？此操作不可撤销！");
            TextArea location = new TextArea(target.toString());
            location.setEditable(false);
            location.setWrapText(true);
            location.setPrefRowCount(4);
            alert.getDialogPane().setContent(location);
            Button confirm = (Button) alert.getDialogPane().lookupButton(ButtonType.OK);
            Button cancel = (Button) alert.getDialogPane().lookupButton(ButtonType.CANCEL);
            confirm.setDefaultButton(false);
            cancel.setDefaultButton(true);
            alert.setOnShown(event -> cancel.requestFocus());
            if (alert.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK
                    || owner != directory || !target.equals(selectedPathProperty().get())) return;
            owner.delete(target, confirmed);
            refreshDirectory();
        } catch (IOException e) {
            recover("删除失败：" + e.getMessage());
        }
    }

    private void importFile() {
        LocalDirectory owner = directory;
        if (owner == null || isImporting()) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("选择要导入的文件");
        Path downloads = Path.of(System.getProperty("user.home"), "Downloads");
        if (Files.isDirectory(downloads) && Files.isReadable(downloads)) {
            chooser.setInitialDirectory(downloads.toFile());
        }
        try {
            File selected = chooser.showOpenDialog(getScene().getWindow());
            if (selected != null && owner == directory) startImport(selected.toPath());
        } catch (IllegalArgumentException e) {
            directoryLabel.setText("无法打开文件选择器：" + e.getMessage());
        }
    }

    private void startImport(Path source) {
        if (directory == null || isImporting()) return;
        LocalDirectory owner = directory;
        long session = generation;
        var task = new Task<Void>() {
            @Override
            protected Void call() throws IOException {
                owner.copy(source, () -> generation != session || Thread.currentThread().isInterrupted());
                return null;
            }
        };
        currentImportTask = task;
        clearDirectory();
        directoryLabel.setText("正在导入：" + source.getFileName());
        task.setOnSucceeded(event -> finishImport(task, session));
        task.setOnFailed(event -> finishImport(task, session));
        new Thread(task, "local-import").start();
    }

    private void finishImport(Task<Void> task, long session) {
        if (currentImportTask != task) return;
        currentImportTask = null;
        fileList.setDisable(false);
        if (session != generation) {
            if (directory != null && listing == null) refreshDirectory();
            return;
        }
        Throwable error = task.getException();
        if (error == null) refreshDirectory();
        else if (error instanceof FileAlreadyExistsException) recover("当前目录已存在同名文件或文件夹");
        else recover("导入失败：" + error.getMessage());
    }
}
