# isa Workspace V1.2.1

isa Workspace 是一个 Windows 桌面工作台，用于在移动 SSD 上组织工作区和本地文件、目录的关联。界面入口为 `WorkspaceFx`，工作区及资源索引存储在 SQLite 中。V1 的设计见 [移动工作区架构](doc/V1/V1_Goal.txt)。

## V1.2.1 更新

Git 页面支持确认后初始化本地仓库，并可在出现所有权异常时临时信任已核实的仓库。资源管理和本地绑定均支持拖动分栏，单击一级条目即可预览文件夹或不超过 1 MiB 的 UTF-8 TXT 文件。

大型目录枚举可能造成短暂卡顿。分栏比例在重启后重置。临时信任对仓库子目录可能无效，建议绑定仓库根目录。Markdown、Word 和 PDF 正文预览仍为候选功能。详见 [V1.2.1 功能与限制](doc/V1/1.2.1.txt)。

## 1.2 本地 Git 变更管理（已收官）

在单窗口左侧选择 Git，查看当前工作区绑定目录的仓库、分支和文件状态。使用 Git 功能时，系统 PATH 中需有可执行的 git 命令。

- 查看文件 Diff，逐个暂存或取消暂存。
- 提交前预览暂存内容。执行本地提交前再次校验暂存区指纹，若内容已变化，请刷新后重新确认。
- 操作异常时提示原因，恢复界面状态。提交仅写入本地仓库。

## 1.3 Git 历史与版本管理

左侧新增独立的 Git 历史标签，提供提交历史和历史 Diff。提交级操作、分支管理和回退列为候选功能。

## V2 服务器及多设备协同

Push、Pull、Fetch 等远程功能延期至 V2。Agent 与 Git 联动保留为后续探索方向，例如审查变更、生成提交说明，并由用户确认提交。

版本文档见 [1.1.1](doc/V1/1.1.1.txt)、[1.2](doc/V1/1.2.txt)、[1.3](doc/V1/1.3.txt)、[V2](doc/V2_Goal.txt)、[V3](doc/V3_Goal.txt) 和 [V4](doc/V4_Goal.txt)。

## 构建依赖（Windows x64）

| 依赖 | V1 使用的版本 | 获取方式 |
| --- | --- | --- |
| JDK | Oracle JDK 21.0.13.0.3（Java 21） | 在 [Oracle Java 下载页](https://www.oracle.com/java/technologies/downloads/#java21) 获取 JDK 21 的 Windows x64 压缩包，解压后使用含 `bin\javac.exe` 的目录。 |
| JavaFX SDK | 21.0.13 | 在 [Gluon JavaFX 下载页](https://gluonhq.com/products/javafx/#downloads) 选择 21.0.13、Windows、x64、SDK，解压后使用含 `lib\javafx.controls.jar` 的目录。 |
| Xerial SQLite JDBC | 3.54.1.0 | 从 [Xerial 发布页](https://github.com/xerial/sqlite-jdbc/releases/tag/3.54.1.0) 下载 `sqlite-jdbc-3.54.1.0.jar`（也可从 Maven Central 获取 `org.xerial:sqlite-jdbc:3.54.1.0`），放入源码根目录下的 `lib`。 |

已有便携包时，也可以直接使用它的 `jdk` 和 `javafx` 目录，并把 `lib\sqlite-jdbc-3.54.1.0.jar` 复制到源码目录对应位置。依赖和构建产物不随 Git 提交。

## 从源码构建和启动

在源码根目录打开 PowerShell，将以下两个示例路径换成实际路径。脚本把应用 JAR 写入 `build\isa-workspace.jar`。

```powershell
$jdk = 'X:\path\to\jdk'
$javafx = 'X:\path\to\javafx-sdk-21.0.13'
.\build.ps1 -JdkHome $jdk -JavaFxHome $javafx

& "$jdk\bin\java.exe" --module-path "$javafx\lib" --add-modules javafx.controls -cp ".\build\isa-workspace.jar;.\lib\sqlite-jdbc-3.54.1.0.jar" WorkspaceFx
```

应用从 JAR 所在目录读取 `workspace.db`，所以此命令使用 `build\workspace.db`。首次启动时可点击「新建工作区」初始化数据库；如需用现有数据验证，可将已关闭应用的数据库副本放在 JAR 旁边。

## 源码与便携目录

- 移动盘上的 `Java\Project\isa Workspace` 是源码目录，含 `src`、`doc` 和构建脚本。
- 移动盘根目录下的 `isa-workspace-portable` 是独立的部署目录，包含 `jdk`、`javafx`、`lib`、`isa-workspace.jar`、`启动工作台.cmd` 和运行数据 `workspace.db`。可在该目录用以下命令直接启动，无需配置系统 Java：

```powershell
& '.\jdk\bin\java.exe' --module-path '.\javafx\lib' --add-modules javafx.controls -cp '.\isa-workspace.jar;.\lib\sqlite-jdbc-3.54.1.0.jar' WorkspaceFx
```

更新便携包时，先关闭工作台，备份部署目录的 `workspace.db`，再用构建生成的 JAR 替换部署目录的同名 JAR。数据库保留在部署目录。
