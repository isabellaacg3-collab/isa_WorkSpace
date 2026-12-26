# isa Workspace V1.4

isa Workspace 是一个 Windows 桌面工作台，用于在移动 SSD 上组织工作区和本地文件、目录的关联。界面入口为 `app.WorkspaceFx`，工作区及资源索引存储在 SQLite 中。V1 的设计见 [移动工作区架构](doc/V1/V1_Goal.txt)。

## V1.4 轻量化文件管理

在“本地管理 → 本地绑定”中选中目录后点击“进入”，用“返回上一级”回到父目录。浏览范围限于绑定目录，不跟随符号链接或 Junction。单击条目可在右侧预览。

“新建”支持文件夹和 TXT。“删除”会永久删除磁盘上的普通 TXT 或空文件夹，确认前请核对完整路径。删除不会经过回收站。

“导入文件”优先打开下载目录，也可选择其他位置。后台复制保留源文件，遇同名目标即停止。导入期间请等待完成再关闭窗口，切换工作区会请求中止尚未完成的复制。详见 [1.4 说明](doc/V1/1.4.txt)。

## V1.3.1 工程结构

[本次调整](doc/V1/1.3.1.txt) 只涉及包组织和构建入口。IDEA 中保持 src 为源码根目录，桌面入口为 `app.WorkspaceFx`，命令行入口为 `app.Main`。测试入口为 `test.GitTest` 和 `test.DatabaseTest`。请在独立测试目录运行，数据库测试会写入当前目录的 workspace-test.db。

## V1.2.2 便携启动

双击便携目录中的 `isa Workspace.exe`。在左侧展开“本地管理”可进入本地绑定、Git 和 Git 历史页面。菜单即时展开或收起。顶栏提供关于页面和设置占位按钮。详见 [1.2.2](doc/V1/1.2.2.txt)、[1.4](doc/V1/1.4.txt) 和 [1.5](doc/V1/1.5.txt)。

## V1.2.1 更新

Git 页面支持确认后初始化本地仓库，并可在出现所有权异常时临时信任已核实的仓库。资源管理和本地绑定均支持拖动分栏，单击一级条目即可预览文件夹或不超过 1 MiB 的 UTF-8 TXT 文件。

大型目录枚举可能造成短暂卡顿。分栏比例在重启后重置。临时信任对仓库子目录可能无效，建议绑定仓库根目录。Markdown、Word 和 PDF 正文预览仍为候选功能。详见 [V1.2.1 功能与限制](doc/V1/1.2.1.txt)。

## 1.2 本地 Git 变更管理（已收官）

在左侧展开“本地管理”并选择 Git，查看当前工作区绑定目录的仓库、分支和文件状态。使用 Git 功能时，系统 PATH 中需有可执行的 git 命令。

- 查看文件 Diff，逐个暂存或取消暂存。
- 提交前预览暂存内容。执行本地提交前再次校验暂存区指纹，若内容已变化，请刷新后重新确认。
- 操作异常时提示原因，恢复界面状态。提交仅写入本地仓库。

## 1.3 Git 历史与版本管理

展开“本地管理”并进入“Git 历史”。点击“刷新历史”读取所有引用可达的提交，按拓扑顺序显示关系图、短 ID、摘要、作者和日期。选中提交后点击“查看历史 Diff”，再选择文件。首次提交展示新增内容，合并提交与第一父提交比较。点击“返回”回到列表。该页面只读，分支管理和回退仍为候选功能。

## V2 服务器及多设备协同

Push、Pull、Fetch 等远程功能延期至 V2。Agent 与 Git 联动保留为后续探索方向，例如审查变更、生成提交说明，并由用户确认提交。

版本文档见 [1.1.1](doc/V1/1.1.1.txt)、[1.2](doc/V1/1.2.txt)、[1.3](doc/V1/1.3.txt)、[V2](doc/V2_Goal.txt)、[V3](doc/V3_Goal.txt) 和 [V4](doc/V4_Goal.txt)。

## 构建依赖（Windows x64）

| 依赖 | V1 使用的版本 | 获取方式 |
| --- | --- | --- |
| JDK | Oracle JDK 21.0.13.0.3（Java 21） | 在 [Oracle Java 下载页](https://www.oracle.com/java/technologies/downloads/#java21) 获取 JDK 21 的 Windows x64 压缩包，解压后使用含 `bin\javac.exe` 的目录。 |
| JavaFX SDK | 21.0.13 | 在 [Gluon JavaFX 下载页](https://gluonhq.com/products/javafx/#downloads) 选择 21.0.13、Windows、x64、SDK，解压后使用含 `lib\javafx.controls.jar` 的目录。 |
| Xerial SQLite JDBC | 3.54.1.0 | 从 [Xerial 发布页](https://github.com/xerial/sqlite-jdbc/releases/tag/3.54.1.0) 下载 `sqlite-jdbc-3.54.1.0.jar`（也可从 Maven Central 获取 `org.xerial:sqlite-jdbc:3.54.1.0`），放入源码根目录下的 `lib`。 |

已有便携包时，也可以直接使用它的 `jdk` 和 `javafx` 目录，并把便携版 `app\sqlite-jdbc-3.54.1.0.jar` 复制到源码目录的 `lib` 下。依赖和构建产物不随 Git 提交。

## 从源码构建和启动

在源码根目录打开 PowerShell，将以下两个示例路径换成实际路径。脚本把应用 JAR 写入 `build\isa-workspace.jar`。

```powershell
$jdk = 'X:\path\to\jdk'
$javafx = 'X:\path\to\javafx-sdk-21.0.13'
.\build.ps1 -JdkHome $jdk -JavaFxHome $javafx

& "$jdk\bin\java.exe" --module-path "$javafx\lib" --add-modules javafx.controls -cp ".\build\isa-workspace.jar;.\lib\sqlite-jdbc-3.54.1.0.jar" app.WorkspaceFx
```

应用从 JAR 所在目录读取 `workspace.db`，所以此命令使用 `build\workspace.db`。首次启动时可点击「新建工作区」初始化数据库；如需用现有数据验证，可将已关闭应用的数据库副本放在 JAR 旁边。

## Windows x64 便携镜像

在源码根目录用 PowerShell 7 执行以下命令。沿用上面的 JDK 21、JavaFX SDK 和 SQLite JDBC 依赖。每次指定新的输出位置，脚本会拒绝覆盖已有镜像。

```powershell
.\package.ps1 -JdkHome $jdk -JavaFxHome $javafx -Version 1.4 -Destination .\dist\1.4
```

脚本在临时目录调用 build.ps1 并用 jpackage 生成应用。将输出目录下 isa Workspace 文件夹中的 EXE、app 和 runtime 一起部署。运行时无需预装 Java。Git 和 Agent 继续使用外部工具。

升级前退出程序并备份现有程序和数据库。整套替换这三个程序组件，保留 EXE 同级的 workspace.db。不要把数据库放入 app，也不要复制测试库。EXE 按自身位置解析数据根目录，直接运行 JAR 时仍以 JAR 所在目录为准。

回滚至 1.2.2 时，先退出应用，再从备份整套恢复 EXE、app 和 runtime。保留当前数据库。
