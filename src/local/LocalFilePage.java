package local;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.scene.layout.BorderPane;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.IOException;

public class LocalFilePage extends BorderPane {
    private Path rootDirectory;
    private Path currentDirectory;

    private final Label directoryLabel = new Label();
    private final Button backButton = new Button("返回上一级");
    private final ListView<Path> fileList = new ListView<>();
    private final HBox actions = new HBox(12);
    private final Button enterButton = new Button("进入");

    public LocalFilePage() {
        actions.getChildren().addAll(enterButton,backButton);
        enterButton.setDisable(true);
        backButton.setDisable(true);
        enterButton.setOnAction(event -> {
            Path selected = fileList.getSelectionModel().getSelectedItem();
            navigateTo(selected);
        });
        backButton.setOnAction(event -> {
            if(currentDirectory != null){
                navigateTo(currentDirectory.getParent());
            }
        });
        fileList.getSelectionModel()
                .selectedItemProperty()
                .addListener((observable, oldValue, newValue) -> {
                    enterButton.setDisable(!canEnter(newValue));
                });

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

        setTop(directoryLabel);
        setCenter(fileList);
    }
    public HBox getActions() {
        return actions;
    }
    public ReadOnlyObjectProperty<Path> selectedPathProperty() {
        return fileList.getSelectionModel().selectedItemProperty();
    }
    public void setRootDirectory(Path directory) {
        clearDirectory();
        if (directory == null) {
            directoryLabel.setText("当前工作区尚未绑定目录");
            return;
        }
        if (!Files.isDirectory(directory)) {
            directoryLabel.setText("目录不存在或无法访问");
            return;
        }

        try {
            rootDirectory = directory.toRealPath();
            currentDirectory = rootDirectory;
            refreshDirectory();
        } catch (IOException e) {
            directoryLabel.setText("无法获取目录的真实路径");
        }
    }
    private void clearDirectory() {
        fileList.getSelectionModel().clearSelection();
        fileList.getItems().clear();
        directoryLabel.setText("");
        rootDirectory = null;
        currentDirectory = null;
        enterButton.setDisable(true);
        backButton.setDisable(true);
    }
    private void refreshDirectory() {
        if (currentDirectory == null) {
            return;
        }

        try (var children = Files.list(currentDirectory)) {
            directoryLabel.setText(currentDirectory.toString());
            fileList.getItems().setAll(children.toList());
            backButton.setDisable(currentDirectory.equals(rootDirectory));
        } catch (IOException | java.io.UncheckedIOException e) {
            directoryLabel.setText("无法读取目录内容");
        }
    }
    private void navigateTo(Path target) {
        if (target == null || rootDirectory == null) {
            return;
        }

        try {
            Path realTarget = target.toRealPath();
            if(!realTarget.startsWith(rootDirectory) || !Files.isDirectory(realTarget)){
                return;
            }
            currentDirectory = realTarget;
            refreshDirectory();
        } catch (IOException e) {
            directoryLabel.setText("无法访问目标目录");
        }
    }
    private boolean canEnter(Path target) {
        if(target == null || rootDirectory == null){
            return false;
        }

        try {
            Path realTarget = target.toRealPath();
            return realTarget.startsWith(rootDirectory) && Files.isDirectory(realTarget);
        } catch (IOException e) {
            return false;
        }
    }
    public void setEmptyMessage(String message) {
        directoryLabel.setText(message);
    }
}
