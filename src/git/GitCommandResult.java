package git;

public class GitCommandResult {
    private final String output;
    private final int exitCode;
    public GitCommandResult(){
        output = "";
        exitCode = -1;
    }
    public GitCommandResult(String output, int exitCode){
        this.output = output;
        this.exitCode = exitCode;
    }
    public String getOutput(){
        return output;
    }
    public int getExitCode(){
        return exitCode;
    }
    public boolean isSuccess(){
        return exitCode == 0;
    }
}
