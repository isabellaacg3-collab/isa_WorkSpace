import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class GitTest {
    public static void main(String[] args) throws IOException , InterruptedException{
        Path workDir = Path.of(System.getProperty("user.dir"));
        System.out.println(GitService.getCurrentBranch(workDir));

        List<GitFileStatus> files = GitService.getFileStatuses(workDir);
        for(GitFileStatus file : files){
            System.out.println(file.getWorkTreeStatus());
        }
        System.out.println("改动记录数量：" + files.size());
    }
}
