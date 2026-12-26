package app;

import database.WorkspaceDatabase;
import git.ui.GitHistoryPage;
import git.ui.GitPage;
import workspace.Asset;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.geometry.Pos;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;

import javafx.scene.layout.HBox;
import java.io.IOException;
import java.nio.file.InvalidPathException;
import javafx.stage.FileChooser;
import java.io.File;
import java.util.List;

import javafx.stage.DirectoryChooser;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.net.URISyntaxException;

import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.beans.binding.Bindings;
import javafx.concurrent.Task;
import local.LocalFilePage;
import local.LocalDirectory;


public class WorkspaceFx extends Application {
    @Override
    public void start(Stage stage) throws URISyntaxException {
        Path databaseFile = resolveWorkspaceRoot().resolve("workspace.db");
        WorkspaceDatabase database = new WorkspaceDatabase(databaseFile);

        Label label = new Label();
        Button button = new Button("刷新工作区");
        ComboBox<String> workspaceList = new ComboBox<>();
        workspaceList.setPrefWidth(200);
        button.setOnAction(event -> {
            if (!Files.isRegularFile(databaseFile)) {
                label.setText("找不到 workspace.db，请检查工作目录");
                return;
            }

            try {
                database.initialize();
                List<String> names = database.findWorkspaceNames();

                String previousName = workspaceList.getSelectionModel().getSelectedItem();

                workspaceList.getSelectionModel().clearSelection();
                workspaceList.getItems().setAll(names);
                label.setText("已读取 " + names.size() + " 个工作区");

                if (previousName != null && names.contains(previousName)) {
                    workspaceList.getSelectionModel().select(previousName);
                } else {
                    workspaceList.getSelectionModel().selectFirst();
                }
            } catch (SQLException exception) {
                label.setText("读取失败：" + exception.getMessage());
            }
        });

        ListView<Asset> assetList = new ListView<>();
        assetList.setMinHeight(0);
        assetList.setMinWidth(0);
        assetList.setCellFactory(list -> new ListCell<Asset>() {
            @Override
            protected void updateItem(Asset asset, boolean empty) {
                super.updateItem(asset, empty);
                setText(empty || asset == null ? null : asset.getName());
            }
        });

        Path workspaceRoot = databaseFile.getParent();
        AssetPreview resourcePreview = new AssetPreview(workspaceRoot, "请选择资源");
        LocalFilePage boundDirectory = new LocalFilePage();
        AssetPreview boundPreview = new AssetPreview(workspaceRoot, "请选择文件或文件夹");
        boundDirectory.selectedPathProperty()
                .addListener((observable, previous, selected) -> boundPreview.showPath(boundDirectory.currentDirectory(), selected));
        ObjectProperty<Asset> boundFolder = new SimpleObjectProperty<>();
        assetList.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, selected) -> resourcePreview.showAsset(selected));

        workspaceList.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldName, selectedName) -> {
                    assetList.getSelectionModel().clearSelection();
                    assetList.getItems().clear();
                    boundFolder.set(null);
                    boundDirectory.setEmptyMessage(selectedName == null ? "请选择工作区" : "当前工作区尚未绑定目录，请点击“指定目录”。");
                    if (selectedName == null) {
                        return;
                    }

                    try {
                        int workspaceId = database.findWorkspaceId(selectedName);
                        assetList.getItems().setAll(database.findWorkspaceAssets(workspaceId));
                        boundFolder.set(database.findBoundAsset(workspaceId));
                        int assetCount = assetList.getItems().size();

                        label.setText(selectedName + " 有 " + assetCount + " 项资源");
                    } catch (SQLException exception) {
                        label.setText("读取资源失败：" + exception.getMessage());
                    }
                });

        Button openButton = new Button("打开资源");
        openButton.disableProperty().bind(
                assetList.getSelectionModel().selectedItemProperty().isNull()
        );
        openButton.setOnAction(event -> {
            Asset asset = assetList.getSelectionModel().getSelectedItem();

            try {
                asset.open(databaseFile.getParent());
                label.setText("已打开 " + asset.getName());
            } catch (IOException | InvalidPathException exception) {
                label.setText("打开失败：" + exception.getMessage());
            }
        });

        Button deleteWorkspaceButton = new Button("删除工作区");
        deleteWorkspaceButton.disableProperty().bind(
                workspaceList.getSelectionModel().selectedItemProperty().isNull()
        );
        deleteWorkspaceButton.setOnAction(event -> {
            String name = workspaceList.getSelectionModel().getSelectedItem();
            Alert confirm = new Alert(
                    Alert.AlertType.CONFIRMATION,
                    "删除「" + name + "」及其所有资源关联？",
                    ButtonType.OK, ButtonType.CANCEL
            );
            confirm.initOwner(stage);
            confirm.setTitle("删除工作区");
            confirm.setHeaderText(null);

            if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
                return;
            }

            try {
                database.deleteWorkspace(name);
                workspaceList.getSelectionModel().clearSelection();
                workspaceList.getItems().remove(name);
                label.setText("已删除工作区 " + name);
            } catch (SQLException exception) {
                label.setText("删除失败：" + exception.getMessage());
            }
        });

        Consumer<Path> registerPath = chosenPath -> {
            Path selectedPath = chosenPath.toAbsolutePath().normalize();
            Path root = databaseFile.getParent().normalize();
            Path sharedRoot = root.resolve("..").normalize();

            String storedPath = selectedPath.startsWith(sharedRoot)
                    ? root.relativize(selectedPath).toString()
                    : selectedPath.toString();

            if (storedPath.isEmpty()) {
                storedPath = ".";
            }

            Path fileName = selectedPath.getFileName();
            String assetName = fileName == null
                    ? selectedPath.toString()
                    : fileName.toString();
            String workspaceName = workspaceList.getSelectionModel().getSelectedItem();

            int addedLinks;
            try {
                addedLinks = database.addAssetToWorkspace(
                        workspaceName, assetName, storedPath);
            } catch (SQLException exception) {
                label.setText("添加失败：" + exception.getMessage());
                return;
            }

            try {
                int workspaceId = database.findWorkspaceId(workspaceName);
                assetList.getItems().setAll(database.findWorkspaceAssets(workspaceId));
                label.setText(addedLinks == 1 ? "已添加 " + assetName : "此文件已在当前工作区");
            } catch (SQLException exception) {
                label.setText("资源已登记，列表刷新失败：" + exception.getMessage());
            }
        };
        MenuItem fileItem = new MenuItem("文件");
        MenuItem directoryItem = new MenuItem("文件夹");
        MenuItem pathItem = new MenuItem("完整路径");
        MenuButton chooseButton = new MenuButton("添加资源", null, fileItem, directoryItem, pathItem);
        chooseButton.disableProperty().bind(
                workspaceList.getSelectionModel().selectedItemProperty().isNull()
        );
        fileItem.setOnAction(event -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("选择文件");
            File selected = chooser.showOpenDialog(stage);
            if (selected != null) {
                registerPath.accept(selected.toPath());
            }
        });
        directoryItem.setOnAction(event -> {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle("选择文件夹");
            File selected = chooser.showDialog(stage);
            if (selected != null) {
                registerPath.accept(selected.toPath());
            }
        });
        pathItem.setOnAction(event -> {
            TextInputDialog dialog = new TextInputDialog();
            dialog.initOwner(stage);
            dialog.setTitle("完整路径");
            dialog.setHeaderText("可粘贴文件、目录或 .lnk 快捷方式的完整路径");
            dialog.setContentText("路径：");

            dialog.showAndWait().ifPresent(text -> {
                String input = text.strip();
                if (input.length() >= 2 && input.startsWith("\"") && input.endsWith("\"")) {
                    input = input.substring(1, input.length() - 1);
                }

                try {
                    Path path = Path.of(input);
                    if (!path.isAbsolute()) {
                        label.setText("请输入完整路径");
                    } else if (!Files.exists(path)) {
                        label.setText("路径不存在或无法访问：" + path);
                    } else {
                        registerPath.accept(path);
                    }
                } catch (InvalidPathException exception) {
                    label.setText("路径格式无效：" + exception.getInput());
                }
            });
        });

        Button createButton = new Button("新建工作区");
        createButton.setOnAction(event -> {
            TextInputDialog dialog = new TextInputDialog();
            dialog.initOwner(stage);
            dialog.setTitle("新建工作区");
            dialog.setHeaderText(null);
            dialog.setContentText("名称");

            dialog.showAndWait().ifPresent(text -> {
                String name = text.strip();
                if (name.isEmpty()) {
                    label.setText("工作区名称不可为空");
                    return;
                }

                try {
                    database.initialize();

                    if (database.addWorkspace(name) == 0) {
                        label.setText("工作区已存在");
                        return;
                    }

                    workspaceList.getItems().add(name);
                    workspaceList.getSelectionModel().select(name);
                    label.setText("已创建 " + name);
                } catch (SQLException exception) {
                    label.setText("创建失败：" + exception.getMessage());
                }
            });
        });

        Button renameButton = new Button("重命名工作区");
        renameButton.disableProperty().bind(
                workspaceList.getSelectionModel().selectedItemProperty().isNull()
        );
        renameButton.setOnAction(event -> {
            String oldName = workspaceList.getSelectionModel().getSelectedItem();
            int selectedIndex = workspaceList.getSelectionModel().getSelectedIndex();

            TextInputDialog dialog = new TextInputDialog(oldName);
            dialog.initOwner(stage);
            dialog.setTitle("重命名工作区");
            dialog.setHeaderText(null);
            dialog.setContentText("名称");

            dialog.showAndWait().ifPresent(text -> {
                String newName = text.strip();
                if (newName.isEmpty()) {
                    label.setText("工作区名称不可为空");
                    return;
                }
                if (newName.equals(oldName)) {
                    label.setText("名称重复");
                    return;
                }
                if (workspaceList.getItems().contains(newName)) {
                    label.setText("工作区已存在");
                    return;
                }

                try {
                    int workspaceId = database.findWorkspaceId(oldName);
                    if (database.renameWorkspace(workspaceId, newName) == 0) {
                        label.setText("找不到要重命名的工作区");
                        return;
                    }

                    workspaceList.getSelectionModel().clearSelection();
                    workspaceList.getItems().set(selectedIndex, newName);
                    workspaceList.getSelectionModel().select(selectedIndex);
                    label.setText("已重命名 " + newName);
                } catch (SQLException exception) {
                    label.setText("重命名失败：" + exception.getMessage());
                }
            });
        });

        BiConsumer<Asset, String> renameAsset = (asset, target) -> {
            TextInputDialog dialog = new TextInputDialog(asset.getName());
            dialog.initOwner(stage);
            dialog.setTitle("重命名" + target);
            dialog.setHeaderText(null);
            dialog.setContentText("名称");

            dialog.showAndWait().ifPresent(text -> {
                String newName = text.strip();
                if (newName.isEmpty()) {
                    label.setText(target + "名称不可为空");
                    return;
                }

                try {
                    int assetId = database.findAssetId(asset.getPath());
                    if (database.renameAsset(assetId, newName) != 1) {
                        label.setText("找不到要重命名的" + target);
                        return;
                    }

                    // 同一路径在资源列表和绑定目录中共用一条资源记录。
                    for (Asset entry : assetList.getItems()) {
                        if (entry.getPath().equals(asset.getPath())) {
                            entry.setName(newName);
                        }
                    }
                    assetList.refresh();
                    Asset selected = assetList.getSelectionModel().getSelectedItem();
                    if (selected != null && selected.getPath().equals(asset.getPath())) {
                        resourcePreview.showAsset(selected);
                    }
                    Asset bound = boundFolder.get();
                    if (bound != null && bound.getPath().equals(asset.getPath())) {
                        bound.setName(newName);
                    }
                    label.setText("已重命名 " + newName);
                } catch (SQLException exception) {
                    label.setText("重命名失败：" + exception.getMessage());
                }
            });
        };

        Button renameAssetButton = new Button("重命名资源");
        renameAssetButton.disableProperty().bind(
                assetList.getSelectionModel().selectedItemProperty().isNull()
        );
        renameAssetButton.setOnAction(event ->
                renameAsset.accept(assetList.getSelectionModel().getSelectedItem(), "资源"));

        Button removeButton = new Button("移除关联");
        removeButton.disableProperty().bind(
                assetList.getSelectionModel().selectedItemProperty().isNull()
        );
        removeButton.setOnAction(event -> {
            String workspaceName = workspaceList.getSelectionModel().getSelectedItem();
            Asset asset = assetList.getSelectionModel().getSelectedItem();

            try {
                int workspaceId = database.findWorkspaceId(workspaceName);
                int assetId = database.findAssetId(asset.getPath());

                int removedLinks = database.removeAssetLink(workspaceId, assetId);
                assetList.getItems().remove(asset);

                label.setText(removedLinks == 1
                        ? "已移除关联 " + asset.getName()
                        : "这条关联已不存在");
            } catch (SQLException exception) {
                label.setText("移除失败：" + exception.getMessage());
            }
        });

        Button locateButton = new Button("打开所在目录");
        locateButton.disableProperty().bind(
                assetList.getSelectionModel().selectedItemProperty().isNull()
        );
        locateButton.setOnAction(event -> {
            Asset asset = assetList.getSelectionModel().getSelectedItem();

            try {
                asset.locate(databaseFile.getParent());
                label.setText("已请求定位" + asset.getName());
            } catch (IOException | InvalidPathException exception) {
                label.setText("定位失败：" + exception.getMessage());
            }
        });

        Button openAgentButton = new Button("启动全局Agent");
        openAgentButton.setOnAction(event -> {
            Path scriptPath = findAgentScript(databaseFile.getParent());
            if(scriptPath != null){
                label.setText("已找到： " + scriptPath.toString());
                try {
                    startAgent(scriptPath, scriptPath.getParent());
                    label.setText("已请求启动全局 Agent");
                } catch (IOException exception) {
                    label.setText("启动失败：" + exception.getMessage());
                }
            }else{
                label.setText("未找到启动项");
            }
        });

        Button openBoundAgentButton = new Button("从绑定工作区启动Agent");
        openBoundAgentButton.disableProperty().bind(
                boundFolder.isNull()
        );
        openBoundAgentButton.setOnAction(event -> {
            Asset boundAsset = boundFolder.get();

            try {
                Path scriptPath = findAgentScript(databaseFile.getParent());
                Path workDir = boundAsset.resolvePath(databaseFile.getParent());

                startAgent(scriptPath, workDir);
                label.setText("已请求启动 Agent：" + boundAsset.getName());
            } catch (IOException | InvalidPathException exception) {
                label.setText("启动失败：" + exception.getMessage());
            }
        });

        Button openResourceAgentButton = new Button("从选中资源启动Agent");
        openResourceAgentButton.disableProperty().bind(
                Bindings.createBooleanBinding(() -> {
                    Asset asset = assetList.getSelectionModel().getSelectedItem();
                    if (asset == null) {
                        return true;
                    }

                    try {
                        Path path = asset.resolvePath(databaseFile.getParent());
                        return !Files.isDirectory(path);
                    } catch (InvalidPathException exception) {
                        return true;
                    }
                }, assetList.getSelectionModel().selectedItemProperty())
        );
        openResourceAgentButton.setOnAction(event -> {
            Asset asset = assetList.getSelectionModel().getSelectedItem();

            try {
                Path scriptPath = findAgentScript(databaseFile.getParent());
                Path workDir = asset.resolvePath(databaseFile.getParent());

                startAgent(scriptPath, workDir);
                label.setText("已请求启动 Agent：" + asset.getName());
            } catch (IOException | InvalidPathException exception) {
                label.setText("启动失败：" + exception.getMessage());
            }
        });

        HBox workspaceActions = new HBox(12,
                new Label("当前工作区："),
                workspaceList,
                button,
                createButton,
                renameButton,
                deleteWorkspaceButton,
                openAgentButton
        );
        workspaceActions.setAlignment(Pos.CENTER_LEFT);

        HBox resourceActions = new HBox(12,
                chooseButton,
                openButton,
                locateButton,
                renameAssetButton,
                removeButton,
                openResourceAgentButton
        );
        resourceActions.setAlignment(Pos.CENTER_LEFT);

        MenuItem chooseBoundFolderButton = new MenuItem("指定目录");
        MenuItem openBoundFolderButton = new MenuItem("打开");
        MenuItem renameBoundFolderButton = new MenuItem("重命名");
        MenuItem unbindFolderButton = new MenuItem("解除绑定");

        openBoundFolderButton.disableProperty().bind(
                boundFolder.isNull()
        );
        openBoundFolderButton.setOnAction(event -> {
            Asset boundAsset = boundFolder.get();

            try {
                boundAsset.open(databaseFile.getParent());
                label.setText("已打开 " + boundAsset.getName());
            } catch (IOException | InvalidPathException exception) {
                label.setText("打开失败：" + exception.getMessage());
            }
        });

        renameBoundFolderButton.disableProperty().bind(
                boundFolder.isNull()
        );
        renameBoundFolderButton.setOnAction(event -> renameAsset.accept(boundFolder.get(), "绑定目录"));

        unbindFolderButton.disableProperty().bind(
                boundFolder.isNull()
        );
        unbindFolderButton.setOnAction(event -> {
            String workspaceName =
                    workspaceList.getSelectionModel().getSelectedItem();

            try {
                int workspaceId = database.findWorkspaceId(workspaceName);
                database.unbindFolder(workspaceId);
                boundFolder.set(null);
                label.setText("已解除绑定");
            } catch (SQLException exception) {
                label.setText("解除绑定失败：" + exception.getMessage());
            }
        });

        chooseBoundFolderButton.disableProperty().bind(
                workspaceList.getSelectionModel().selectedItemProperty().isNull()
        );
        chooseBoundFolderButton.setOnAction(event -> {
            String workspaceName = workspaceList.getSelectionModel().getSelectedItem();

            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle("指定绑定目录");
            File selected = chooser.showDialog(stage);

            if (selected == null) {
                return;
            }

            Path selectedPath = selected.toPath().toAbsolutePath().normalize();
            if (!Files.isDirectory(selectedPath)) {
                label.setText("请选择一个可访问的文件夹");
                return;
            }

            Path rootPath = databaseFile.getParent().normalize();
            Path sharedRoot = rootPath.resolve("..").normalize();

            String storedPath = selectedPath.startsWith(sharedRoot)
                    ? rootPath.relativize(selectedPath).toString()
                    : selectedPath.toString();

            if (storedPath.isEmpty()) {
                storedPath = ".";
            }

            Path fileName = selectedPath.getFileName();
            String assetName = fileName == null
                    ? selectedPath.toString()
                    : fileName.toString();

            try {
                int workspaceId = database.findWorkspaceId(workspaceName);
                database.bindFolder(workspaceName, assetName, storedPath);
                boundFolder.set(null);
                boundFolder.set(database.findBoundAsset(workspaceId));
                label.setText("已绑定目录：" + selectedPath);
            } catch (SQLException exception) {
                label.setText("绑定失败：" + exception.getMessage());
            }
        });

        MenuButton bindingMenu = new MenuButton(
                "绑定操作", null,
                chooseBoundFolderButton,
                openBoundFolderButton,
                renameBoundFolderButton,
                unbindFolderButton
        );

        HBox boundActions = new HBox(
                12, bindingMenu,
                boundDirectory.getActions(),
                openBoundAgentButton
        );
        boundActions.setAlignment(Pos.CENTER_LEFT);

        SplitPane resourcePage = previewPage("资源列表", assetList, resourcePreview);
        SplitPane boundPage = previewPage("绑定目录", boundDirectory, boundPreview);

        GitPage gitPage = new GitPage();
        GitHistoryPage gitHistoryPage = new GitHistoryPage();
        gitPage.setWorkDir(null);
        gitHistoryPage.setWorkDir(null);
        boundFolder.addListener((observable, previous, selected) -> {
            if (selected == null) {
                gitPage.setWorkDir(null);
                gitHistoryPage.setWorkDir(null);
                boundDirectory.setRootDirectory(null);
            } else {
                Path workDir = selected.resolvePath(databaseFile.getParent());
                gitPage.setWorkDir(workDir);
                gitHistoryPage.setWorkDir(workDir);
                boundDirectory.setRootDirectory(workDir);
            }
        });
        Button resourcePageButton = new Button("资源管理");
        Button localManagementButton = new Button("本地管理");
        Button boundPageButton = new Button("本地绑定");
        Button gitPageButton = new Button("Git");
        Button gitHistoryPageButton = new Button("Git 历史");
        for (Button navigationButton : List.of(resourcePageButton, localManagementButton,boundPageButton, gitPageButton, gitHistoryPageButton)){
            navigationButton.setMaxWidth(Double.MAX_VALUE);
        }
        VBox localMenu = new VBox(8, boundPageButton,gitPageButton,gitHistoryPageButton);
        VBox navigation = new VBox(12, resourcePageButton, localManagementButton ,localMenu);

        localMenu.setVisible(false);
        localMenu.managedProperty().bind(localMenu.visibleProperty());
        localManagementButton.setOnAction(event -> {
            localMenu.setVisible(!localMenu.isVisible());
        });

        BorderPane content = new BorderPane();
        content.setTop(resourceActions);
        content.setCenter(resourcePage);

        BorderPane root = new BorderPane();

        Button settingsButton = new Button("设置");
        Button aboutButton = new Button("关于");
        settingsButton.setDisable(true);

        HBox softwareActions = new HBox(12, settingsButton, aboutButton);
        softwareActions.setAlignment(Pos.CENTER_RIGHT);
        VBox topArea = new VBox(8,softwareActions,workspaceActions);
        VBox aboutPage = new VBox(12,
                new Label("isa Workspace"),
                new Label("Version 1.4"),
                new Label("Developer: isa.ss")
        );
        aboutPage.setAlignment(Pos.CENTER);

        root.setTop(topArea);
        root.setLeft(navigation);
        root.setCenter(content);
        root.setBottom(label);

        resourcePageButton.setOnAction(event -> {
            content.setTop(resourceActions);
            content.setCenter(resourcePage);
        });
        boundPageButton.setOnAction(event -> {
            content.setTop(boundActions);
            content.setCenter(boundPage);
        });
        gitPageButton.setOnAction(event -> {
            content.setTop(gitPage.getActions());
            content.setCenter(gitPage);
        });
        gitHistoryPageButton.setOnAction(event -> {
            content.setTop(gitHistoryPage.getActions());
            content.setCenter(gitHistoryPage);
        });
        aboutButton.setOnAction(event ->{
            content.setTop(null);
            content.setCenter(aboutPage);
        });

        Scene scene = new Scene(root, 1280, 720);

        stage.setTitle("isa Workspace");
        stage.setOnCloseRequest(event -> {
            if (boundDirectory.isImporting()) {
                event.consume();
                label.setText("文件正在导入，请等待操作完成后再关闭窗口");
            }
        });
        stage.setScene(scene);
        stage.show();
        button.fire();
    }

    private static SplitPane previewPage(String title, Region list, AssetPreview preview) {
        VBox left = new VBox(6, new Label(title), list);
        VBox right = new VBox(6, new Label("预览"), preview);
        left.setMinWidth(0);
        right.setMinWidth(0);
        VBox.setVgrow(list, Priority.ALWAYS);
        VBox.setVgrow(preview, Priority.ALWAYS);
        SplitPane page = new SplitPane(left, right);
        page.setDividerPositions(0.3);
        return page;
    }

    private static class AssetPreview extends VBox {
        private final Path root;
        private String emptyMessage;
        private final Label details = new Label();
        private final ListView<Path> entries = new ListView<>();
        private final TextArea textPreview = new TextArea();
        private Task<?> currentPreviewTask;

        AssetPreview(Path root, String emptyMessage) {
            super(6);
            this.root = root;
            this.emptyMessage = emptyMessage;
            setMinWidth(0);
            setMinHeight(0);
            details.setWrapText(true);
            entries.setCellFactory(list -> new ListCell<>() {
                @Override
                protected void updateItem(Path path, boolean empty) {
                    super.updateItem(path, empty);
                    setText(empty || path == null ? null : path.getFileName().toString());
                }
            });
            details.setMinWidth(0);
            entries.setMinHeight(0);
            entries.setMinWidth(0);
            entries.managedProperty().bind(entries.visibleProperty());
            VBox.setVgrow(entries, Priority.ALWAYS);
            textPreview.setEditable(false);
            textPreview.setWrapText(true);
            textPreview.setMinHeight(0);
            textPreview.setMinWidth(0);
            textPreview.managedProperty().bind(textPreview.visibleProperty());
            VBox.setVgrow(textPreview,Priority.ALWAYS);
            getChildren().addAll(details, entries,textPreview);
            showAsset(null);
        }

        void setEmptyMessage(String message) {
            emptyMessage = message;
            showAsset(null);
        }
        private String readTextPreview(Path path) throws IOException {
            long size = Files.size(path);
            if (size > 1024 * 1024) {
                return "文件过大，暂不支持预览";
            }

            return Files.readString(path);
        }
        private void loadTextPreview(Path path) {
            Task<String> task = new Task<>() {
                @Override
                protected String call() throws Exception {
                    return  readTextPreview(path);
                }
            };
            currentPreviewTask = task;

            task.setOnSucceeded(event -> {
                if (task != currentPreviewTask) {
                    return;
                }

                textPreview.setText(task.getValue());
            });
            task.setOnFailed(event -> {
                if(task != currentPreviewTask){
                    return;
                }

                textPreview.setText("无法读取文本：" + task.getException().getMessage());
            });

            Thread thread = new Thread(task);
            thread.setDaemon(true);
            thread.start();
        }
        private void clearPreview() {
            if (currentPreviewTask != null) {
                currentPreviewTask.cancel();
            }
            currentPreviewTask = null;
            entries.getSelectionModel().clearSelection();
            entries.getItems().clear();
            entries.setVisible(false);
            textPreview.clear();
            textPreview.setVisible(false);
            details.setText(emptyMessage);
        }

        void showAsset(Asset asset) {
            clearPreview();
            if (asset == null) return;
            try {
                showDetails(asset.resolvePath(root).toAbsolutePath().normalize(), asset.getName());
            } catch (InvalidPathException exception) {
                details.setText("名称：" + asset.getName() + "\n路径格式无效：" + asset.getPath());
            }
        }

        private record Preview(String type, String text, List<Path> children) {}

        void showPath(LocalDirectory directory, Path path) {
            clearPreview();
            if (path == null || directory == null) return;
            String name = path.getFileName().toString();
            String info = "名称：" + name + "\n路径：" + path;
            details.setText(info + "\n正在读取……");
            var task = new Task<Preview>() {
                @Override
                protected Preview call() throws IOException {
                    var attributes = directory.entry(path);
                    if (attributes.isDirectory()) {
                        return new Preview("文件夹", null, directory.list(path));
                    }
                    int dot = name.lastIndexOf('.');
                    String type = dot > 0 && dot < name.length() - 1 ? name.substring(dot) : "文件";
                    if (!type.equalsIgnoreCase(".txt")) return new Preview(type, null, null);
                    int limit = 1024 * 1024;
                    byte[] bytes = directory.readText(path, limit);
                    String text = bytes.length > limit ? "文件过大，暂不支持预览"
                            : java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                                    .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
                    return new Preview(type, text, null);
                }
            };
            currentPreviewTask = task;
            task.setOnSucceeded(event -> {
                if (task != currentPreviewTask) return;
                Preview result = task.getValue();
                details.setText(info + "\n类型：" + result.type());
                if (result.children() != null) {
                    entries.setPlaceholder(new Label("空文件夹"));
                    entries.getItems().setAll(result.children());
                    entries.setVisible(true);
                } else if (result.text() != null) {
                    textPreview.setText(result.text());
                    textPreview.setVisible(true);
                }
            });
            task.setOnFailed(event -> {
                if (task == currentPreviewTask) details.setText(info + "\n无法预览：" + task.getException().getMessage());
            });
            Thread.startVirtualThread(task);
        }

        private void showDetails(Path path, String name) {
            String info = "名称：" + name + "\n路径：" + path;
            if (!Files.exists(path)) {
                details.setText(info + "\n路径不存在或无法访问");
                return;
            }
            if (!Files.isDirectory(path)) {
                String fileName = path.getFileName().toString();
                int dot = fileName.lastIndexOf('.');
                String type = dot > 0 && dot < fileName.length() - 1 ? fileName.substring(dot) : "文件";
                details.setText(info + "\n类型：" + type);
                if (type.equalsIgnoreCase(".txt")) {
                    textPreview.setVisible(true);
                    textPreview.setText("正在加载文本内容……");
                    loadTextPreview(path);
                }
                return;
            }

            Path folderName = path.getFileName();
            if (folderName != null && !folderName.toString().equals(name)) {
                info += "\n目录名：" + folderName;
            }
            details.setText(info + "\n类型：文件夹");
            entries.setVisible(true);
            entries.setPlaceholder(new Label("空文件夹"));
            try (var children = Files.list(path)) {
                entries.getItems().setAll(children.toList());
            } catch (IOException | java.io.UncheckedIOException exception) {
                entries.setPlaceholder(new Label("无法读取目录内容，请检查访问权限"));
            }
        }
    }

    private static Path resolveWorkspaceRoot() throws URISyntaxException {
        // jpackage puts the JAR under app/, but workspace.db stays beside the launcher.
        String launcher = System.getProperty("jpackage.app-path");
        if (launcher != null && !launcher.isBlank()) {
            return Path.of(launcher).toAbsolutePath().normalize().getParent();
        }

        Path codeLocation = Path.of(
                WorkspaceFx.class.getProtectionDomain()
                        .getCodeSource()
                        .getLocation()
                        .toURI()
        ).toAbsolutePath().normalize();

        if (Files.isRegularFile(codeLocation)) {
            return codeLocation.getParent();
        }

        return Path.of(".").toAbsolutePath().normalize();
    }
    private static Path findAgentScript(Path startDir){
        Path currentPath = startDir;
        while (currentPath != null){
            Path candidate = currentPath.resolve("启动全局Agent.cmd");
            if(Files.isRegularFile(candidate)){
                return candidate;
            }
            currentPath = currentPath.getParent();
        }
        return null;
    }
    private static void startAgent(Path scriptPath, Path workDir) throws IOException {

        if (scriptPath == null || !Files.isRegularFile(scriptPath)) {
            throw new IOException("找不到 Agent 启动脚本");
        }

        Path directory = workDir.toAbsolutePath().normalize();
        if (!Files.isDirectory(directory)) {
            throw new IOException("工作目录不存在或无法访问");
        }

        ProcessBuilder launcher = new ProcessBuilder(
                "powershell.exe", "-NoProfile", "-NonInteractive",
                "-WindowStyle", "Hidden", "-Command",
                "Start-Process -FilePath $env:IWS_AGENT_LAUNCHER -ErrorAction Stop"
        );

        launcher.environment().put(
                "IWS_AGENT_LAUNCHER", scriptPath.toAbsolutePath().toString()
        );
        launcher.environment().put(
                "IWS_AGENT_WORKDIR", directory.toString()
        );

        launcher.redirectError(ProcessBuilder.Redirect.INHERIT);
        launcher.start();
    }
    public static void main(String[] args) {
        launch(args);
    }
}