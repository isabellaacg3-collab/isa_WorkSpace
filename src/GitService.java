import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class GitService {
    public static GitCommandResult runGitCommand(Path workDir, String...args)
            throws IOException,InterruptedException {
        List<String> command = new ArrayList<>();
        command.add("git");
        for (String arg : args){
            command.add(arg);
        }

        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(workDir.toFile());
        builder.redirectErrorStream(true);
        Process process = builder.start();
        InputStream input = process.getInputStream();
        byte[] bytes = input.readAllBytes();
        String output = new String(bytes, StandardCharsets.UTF_8);
        int exitCode = process.waitFor();

        return new GitCommandResult(output,exitCode);
    }
    public static Path findRepositoryRoot(Path workDir)
            throws IOException, InterruptedException {
        GitCommandResult result = runGitCommand(
                workDir, "rev-parse", "--show-toplevel"
        );
        if(!result.isSuccess()){
            return null;
        }
        return Path.of(result.getOutput().strip());
    }
    public static String getCurrentBranch(Path workDir)
            throws IOException, InterruptedException {
        GitCommandResult result = runGitCommand(
                workDir,"branch", "--show-current"
        );
        if(!result.isSuccess()){
            return null;
        }
        return result.getOutput().strip();
    }
    public static List<GitFileStatus> getFileStatuses(Path workDir)
            throws IOException, InterruptedException {
        GitCommandResult result = GitService.runGitCommand(
                workDir, "-c", "core.quotepath=false","status", "--porcelain=v1"
        );
        if (!result.isSuccess()) {
            throw new IOException(result.getOutput());
        }

        List<GitFileStatus> files = new ArrayList<>();
        String[] lines = result.getOutput().split("\\R");
        for (String line : lines) {
            if(line.isBlank()){
                continue;
            }

            char indexStatus = line.charAt(0);
            char workTreeStatus = line.charAt(1);
            String filePath = line.substring(3);
            GitFileStatus file = new GitFileStatus(
                    indexStatus, workTreeStatus, filePath
            );
            files.add(file);
        }

        return files;
    }
    public static GitStatus getStatus(Path workDir)
            throws IOException, InterruptedException {
        Path root = findRepositoryRoot(workDir);
        if(root == null){
            return null;
        }

        String branch = getCurrentBranch(root);
        List<GitFileStatus> files = getFileStatuses(root);

        return new GitStatus(root,branch,files);
    }
    public static String getDiff(Path root, String filePath, DiffMode mode)
            throws IOException, InterruptedException {
        GitCommandResult result = switch (mode) {
            case ALL -> runGitCommand(
                    root, "diff", "HEAD", "--", filePath
            );
            case UNSTAGED -> runGitCommand(
                    root,"diff","--",filePath
            );
            case STAGED -> runGitCommand(
                    root,"diff","--cached","--",filePath
            );
        };

        if (!result.isSuccess()) {
            throw new IOException(result.getOutput());
        }

        return result.getOutput();
    }
}
