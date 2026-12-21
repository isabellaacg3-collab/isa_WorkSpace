package git;

import java.util.List;

public class GitCommit {
    private final String hash;
    private final String author;
    private final String date;
    private final String subject;
    private final List<String> parents;
    private final String refs;
    public GitCommit(String hash,String author,String date,String subject,List<String> parents,String refs){
        this.hash = hash;
        this.author = author;
        this.date = date;
        this.subject = subject;
        this.parents = List.copyOf(parents);
        this.refs = refs;
    }
    public String getAuthor() {
        return author;
    }
    public String getDate() {
        return date;
    }
    public String getHash() {
        return hash;
    }
    public String getSubject() {
        return subject;
    }
    public List<String> getParents() {
        return parents;
    }
    public String getRefs() {
        return refs;
    }
}
