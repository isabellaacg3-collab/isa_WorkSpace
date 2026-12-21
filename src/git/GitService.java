package git;

import git.GitCommandResult;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class GitService {
    private static final Set<Path> trustedRepositories = ConcurrentHashMap.newKeySet();
    public static void trustRepository(Path root) {
        trustedRepositories.add(root.toAbsolutePath().normalize());
    }
    public static GitCommandResult runGitCommand(Path workDir, String...args)
            throws IOException,InterruptedException {
        List<String> command = new ArrayList<>();
        command.add("git");

        Path normalizedDir = workDir.toAbsolutePath().normalize();
        if (trustedRepositories.contains(normalizedDir)) {
            command.add("-c");
            command.add("safe.directory=" + normalizedDir.toString().replace('\\', '/'));
        }

        for (String arg : args){
            command.add(arg);
        }

        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(workDir.toFile());
        Process process = builder.start();
        // Keep warnings out of machine-readable stdout, draining both pipes concurrently.
        FutureTask<byte[]> errors = new FutureTask<>(() -> {
            try (InputStream stream = process.getErrorStream()) {
                return stream.readAllBytes();
            }
        });
        Thread.startVirtualThread(errors);
        FutureTask<byte[]> stdout = new FutureTask<>(() -> {
            try (InputStream input = process.getInputStream()) {
                return input.readAllBytes();
            }
        });
        Thread.startVirtualThread(stdout);
        try {
            process.getOutputStream().close();
            String output = new String(stdout.get(), StandardCharsets.UTF_8);
            int exitCode = process.waitFor();
            String error = new String(errors.get(), StandardCharsets.UTF_8);
            if (exitCode != 0 && !error.isBlank()) {
                output = error + output;
            }

            return new GitCommandResult(output, exitCode);
        } catch (ExecutionException exception) {
            throw new IOException(exception.getCause());
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }
    public static GitRepositoryResult inspectRepository(Path workDir)
            throws IOException, InterruptedException {
        GitCommandResult result = runGitCommand(
                workDir, "rev-parse", "--show-toplevel"
        );
        if (result.isSuccess()) {
            Path root = Path.of(result.getOutput().stripTrailing());

            return new GitRepositoryResult(GitRepositoryState.READY,root,"");
        }

        String message = result.getOutput().strip();
        if(message.contains("dubious ownership")){
            return new GitRepositoryResult(GitRepositoryState.DUBIOUS_OWNERSHIP,null,message);
        }
        if(message.contains("not a git repository")){
            return new GitRepositoryResult(GitRepositoryState.NOT_REPOSITORY,null,message);
        }

        return new GitRepositoryResult(GitRepositoryState.ERROR, null, message);
    }
    public static void initRepository(Path workDir)
            throws IOException, InterruptedException {
        GitRepositoryResult result = inspectRepository(workDir);
        if (result.getState() != GitRepositoryState.NOT_REPOSITORY) {
            throw new IOException("当前目录不允许初始化 Git 仓库");
        }

        Path gitPath = workDir.resolve(".git");
        if (!Files.notExists(gitPath, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("目录中已存在 .git 或无法确认其状态");
        }

        GitCommandResult initResult = runGitCommand(
                workDir,"init", "-b","main"
        );
        if(!initResult.isSuccess()){
            throw new IOException(initResult.getOutput());
        }
    }
    public static Path findRepositoryRoot(Path workDir)
            throws IOException, InterruptedException {
        GitRepositoryResult result = inspectRepository(workDir);
        return result.isReady() ? result.getRepositoryRoot() : null;
    }
    public static String getCurrentBranch(Path workDir)
            throws IOException, InterruptedException {
        GitCommandResult result = runGitCommand(
                workDir,"branch", "--show-current"
        );
        if(!result.isSuccess()){
            throw new IOException(result.getOutput());
        }

        return result.getOutput().strip();
    }
    public static List<GitFileStatus> getFileStatuses(Path workDir)
            throws IOException, InterruptedException {
        GitCommandResult result = runGitCommand(
                workDir, "--no-optional-locks", "status", "--porcelain=v1", "-z", "--renames"
        );
        if (!result.isSuccess()) {
            throw new IOException(result.getOutput());
        }

        String output = result.getOutput();
        List<GitFileStatus> files = new ArrayList<>();
        int offset = 0;
        while (offset < output.length()) {
            int end = output.indexOf('\0', offset);
            if (end < offset + 4 || output.charAt(offset + 2) != ' ') {
                throw new IOException("Git 状态记录不完整");
            }

            char index = output.charAt(offset);
            char tree = output.charAt(offset + 1);
            String path = output.substring(offset + 3, end);
            offset = end + 1;
            String original = null;
            // In -z mode the destination comes first, then the original path.
            if (index == 'R' || tree == 'R' || index == 'C' || tree == 'C') {
                end = output.indexOf('\0', offset);
                if (end <= offset) {
                    throw new IOException("Git 状态记录缺少原路径");
                }
                original = output.substring(offset, end);
                offset = end + 1;
            }
            files.add(new GitFileStatus(index, tree, path, original));
        }
        return files;
    }
    public static GitStatus getStatus(Path workDir)
            throws IOException, InterruptedException {
        GitRepositoryResult result = inspectRepository(workDir);
        if (!result.isReady()) {
            return new GitStatus(result, "", List.of());
        }

        Path root = result.getRepositoryRoot();
        String branch = getCurrentBranch(root);
        List<GitFileStatus> files = getFileStatuses(root);

        return new GitStatus(result,branch,files);
    }
    private static String diffBase(Path root) throws IOException, InterruptedException {
        GitCommandResult head = runGitCommand(
                root, "rev-parse", "--verify", "--quiet", "HEAD"
        );
        if (head.isSuccess()) {
            return head.getOutput().strip();
        }
        if (head.getExitCode() != 1) {
            throw new IOException(head.getOutput());
        }

        // An unborn branch compares against the empty tree in this repository's hash format.
        GitCommandResult empty = runGitCommand(
                root, "hash-object", "-t", "tree", "--stdin"
        );
        if (!empty.isSuccess()) {
            throw new IOException(empty.getOutput());
        }
        return empty.getOutput().strip();
    }
    public static String getDiff(Path root, String filePath, DiffMode mode)
            throws IOException, InterruptedException {
        GitCommandResult result = switch (mode) {
            case ALL -> runGitCommand(
                    root, "--literal-pathspecs", "diff", diffBase(root), "--", filePath
            );
            case UNSTAGED -> runGitCommand(
                    root, "--literal-pathspecs", "diff", "--", filePath
            );
            case STAGED -> runGitCommand(
                    root, "--literal-pathspecs", "diff", "--cached", "--", filePath
            );
        };
        if (!result.isSuccess()) {
            throw new IOException(result.getOutput());
        }

        return result.getOutput();
    }
    public static String getUntrackedDiff(Path root, String filePath)
            throws IOException, InterruptedException {
        GitCommandResult result = runGitCommand(
                root, "--literal-pathspecs", "diff", "--no-index", "--", "/dev/null", filePath
        );
        if (result.getExitCode() != 0 && result.getExitCode() != 1) {
            throw new IOException(result.getOutput());
        }
        if (result.getExitCode() == 1 && !result.getOutput().startsWith("diff --git")) {
            throw new IOException(result.getOutput());
        }

        return result.getOutput();
    }
    public static boolean hasStagedChanges(Path root)
            throws IOException, InterruptedException {
        GitCommandResult result = runGitCommand(
                root, "diff", "--cached", "--quiet", "--"
        );

        return switch (result.getExitCode()) {
            case 0 -> false;
            case 1 -> true;
            default -> throw new IOException(result.getOutput());
        };
    }
    public static String getIndexTree(Path root)
            throws IOException, InterruptedException {
        GitCommandResult result = runGitCommand(
                root, "write-tree"
        );
        if (!result.isSuccess()) {
            throw new IOException(result.getOutput());
        }

        return result.getOutput().strip();
    }
    public static String commit(Path root, String message, String expectedTree)
            throws IOException, InterruptedException {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("提交信息不能为空");
        }
        if (!hasStagedChanges(root)) {
            throw new IOException("暂存区没有可提交的改动");
        }

        String currentTree = getIndexTree(root);
        if(expectedTree == null || !expectedTree.equals(currentTree)){
            throw new IOException("暂存区已发生变化，请重新预览");
        }

        GitCommandResult result = runGitCommand(
                root, "commit","-m",message
        );
        if (!result.isSuccess()) {
            throw new IOException(result.getOutput());
        }

        return result.getOutput();
    }
    public static void stageFile(Path root, String filePath)
            throws IOException, InterruptedException {
        changeStage(root, filePath, null, true);
    }
    public static void unstageFile(Path root, String filePath)
            throws IOException, InterruptedException {
        changeStage(root, filePath, null, false);
    }
    public static synchronized void changeStage(Path root, String path, GitFileStatus expected, boolean stage)
            throws IOException, InterruptedException {
        Path actualRoot = findRepositoryRoot(root);
        if (actualRoot == null || !Files.isSameFile(root, actualRoot)) {
            throw new IOException("仓库根目录已变化，请刷新");
        }

        GitFileStatus current = null;
        for (GitFileStatus file : getFileStatuses(root)) {
            if (file.getFilePath().equals(path)) {
                if (current != null) {
                    throw new IOException("同一路径存在多条状态，请刷新后检查");
                }
                current = file;
            }
        }
        if (current == null || !(stage ? current.canStage() : current.canUnstage())) {
            throw new IOException("当前文件状态不允许此操作，请刷新");
        }
        if (expected != null && (!path.equals(expected.getFilePath())
                || current.getIndexStatus() != expected.getIndexStatus()
                || current.getWorkTreeStatus() != expected.getWorkTreeStatus())) {
            throw new IOException("文件状态已变化，请刷新后重试");
        }

        Path target = actualRoot.resolve(path).normalize();
        if (!target.startsWith(actualRoot)
                || target.equals(actualRoot)
                || Files.isDirectory(target)
                || path.indexOf('\uFFFD') >= 0) {
            throw new IOException("无法确认单个文件路径");
        }
        for (Path parent = target.getParent(); !parent.equals(actualRoot); parent = parent.getParent()) {
            if (Files.isSymbolicLink(parent)) {
                throw new IOException("文件路径经过符号链接");
            }
        }
        if (stage && current.getWorkTreeStatus() == 'D') {
            if (!Files.notExists(target, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("文件删除状态已变化");
            }
        } else if (stage && !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("只能暂存普通文件");
        }

        // A missing directory or submodule can still match entries in the index.
        GitCommandResult indexed = runGitCommand(
                actualRoot, "--literal-pathspecs", "ls-files", "--stage", "-z", "--", path
        );
        if (!indexed.isSuccess()) {
            throw new IOException(indexed.getOutput());
        }

        String entry = indexed.getOutput();
        if (!entry.isEmpty() && (entry.startsWith("160000 ")
                || !entry.endsWith("\t" + path + "\0")
                || entry.indexOf('\0') != entry.length() - 1)) {
            throw new IOException("目标不是单个普通文件");
        }

        GitCommandResult result = runGitCommand(
                actualRoot, "--literal-pathspecs", stage ? "add" : "reset", "--", path
        );
        if (!result.isSuccess()) {
            throw new IOException(result.getOutput());
        }
    }
    public static List<GitCommit> getCommitHistory(Path workDir)
            throws IOException, InterruptedException {
        GitCommandResult result = runGitCommand(
                workDir, "log", "--all", "--topo-order", "--no-color", "--no-show-signature",
                "--encoding=UTF-8", "-z", "--format=%H%x00%an%x00%aI%x00%P%x00%D%x00%s", "--"
        );
        if (!result.isSuccess()) {
            throw new IOException(result.getOutput());
        }

        // Preserve empty subjects and refs, including the last record.
        String[] fields = result.getOutput().split("\0", -1);
        if ((fields.length - 1) % 6 != 0 || !fields[fields.length - 1].isEmpty()) {
            throw new IOException("Git 历史记录不完整");
        }
        List<GitCommit> commits = new ArrayList<>();
        for (int i = 0; i < fields.length - 1; i += 6) {
            if (!fields[i].matches("[0-9a-f]{40}|[0-9a-f]{64}")) {
                throw new IOException("Git 提交 ID 格式异常");
            }
            String parents = fields[i + 3];
            commits.add(new GitCommit(fields[i], fields[i + 1], fields[i + 2], fields[i + 5],
                    parents.isEmpty() ? List.of() : List.of(parents.split(" ")), fields[i + 4]));
        }
        return commits;
    }

    public static List<GitCommitFile> getCommitFiles(Path workDir, GitCommit commit)
            throws IOException, InterruptedException {
        GitCommandResult result;
        if (commit.getParents().isEmpty()) {
            result = runGitCommand(
                    workDir, "diff-tree", "--no-commit-id", "--name-status", "-r",
                    "--root", "-M", "-z", "--no-relative", commit.getHash(), "--"
            );
        } else {
            String firstParent = commit.getParents().get(0);
            result = runGitCommand(
                    workDir,"diff", "--name-status", "-M", "-z", "--no-relative", firstParent, commit.getHash(), "--"
            );
        }
        if (!result.isSuccess()) {
            throw new IOException(result.getOutput());
        }
        if (result.getOutput().isEmpty()) {
            return List.of();
        }

        String[] values = result.getOutput().split("\0");
        List<GitCommitFile> files = new ArrayList<>();
        int i = 0;
        while (i < values.length) {
            String status = values[i++];
            int required = status.startsWith("R") ? 2 : 1;
            if (values.length - i < required) {
                throw new IOException("Git 文件变更记录格式异常");
            }

            String originalPath = null;
            if (status.startsWith("R")) {
                originalPath = values[i++];
            }

            String path = values[i++];

            files.add(new GitCommitFile(status,path,originalPath));
        }

        return files;
    }
    public static String getCommitDiff(Path workDir, GitCommit commit, GitCommitFile file)
            throws IOException, InterruptedException {
        // Git reports paths from the repository root even when a subdirectory is bound.
        GitRepositoryResult repository = inspectRepository(workDir);
        if (!repository.isReady()) {
            throw new IOException(repository.getMessage());
        }
        boolean initial = commit.getParents().isEmpty();
        List<String> args = new ArrayList<>(List.of("--literal-pathspecs", initial ? "diff-tree" : "diff",
                "--no-color", "--no-ext-diff", "--no-textconv", "--no-relative", "-M", "-p"));
        if (initial) {
            args.addAll(List.of("--no-commit-id", "-r", "--root"));
        } else {
            args.add(commit.getParents().getFirst());
        }
        args.add(commit.getHash());
        args.add("--");
        if (file.getOriginalPath() != null) {
            args.add(file.getOriginalPath());
        }
        args.add(file.getPath());
        GitCommandResult result = runGitCommand(repository.getRepositoryRoot(), args.toArray(String[]::new));
        if (!result.isSuccess()) {
            throw new IOException(result.getOutput());
        }
        return result.getOutput();
    }
}
