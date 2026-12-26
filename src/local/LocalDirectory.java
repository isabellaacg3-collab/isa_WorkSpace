package local;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BooleanSupplier;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

// One snapshot per navigation. Background operations never read mutable UI paths.
public final class LocalDirectory {
    private final Path root;
    final Path path;
    private final BasicFileAttributes rootInfo;
    private final BasicFileAttributes directoryInfo;

    LocalDirectory(Path directory) throws IOException {
        root = directory.toAbsolutePath().normalize();
        path = root;
        rootInfo = directoryInfo = directory(root);
    }

    private LocalDirectory(LocalDirectory previous, Path target) throws IOException {
        root = previous.root;
        rootInfo = previous.rootInfo;
        path = target;
        directoryInfo = directory(target);
        check();
    }

    private static BasicFileAttributes attributes(Path file) throws IOException {
        var info = Files.readAttributes(file, BasicFileAttributes.class, NOFOLLOW_LINKS);
        if (info.isSymbolicLink() || info.isOther() || !file.toRealPath().equals(file)) {
            throw new IOException("禁止访问链接或重定向路径：" + file);
        }
        return info;
    }

    private static BasicFileAttributes directory(Path file) throws IOException {
        var info = attributes(file);
        if (!info.isDirectory()) throw new IOException("目录无效：" + file);
        return info;
    }

    private static boolean same(BasicFileAttributes a, BasicFileAttributes b) {
        // Windows may not supply a fileKey.
        return Objects.equals(a.fileKey(), b.fileKey()) && a.creationTime().equals(b.creationTime())
                && a.isDirectory() == b.isDirectory() && a.isRegularFile() == b.isRegularFile();
    }

    void check() throws IOException {
        if (!path.startsWith(root) || !same(rootInfo, directory(root))) {
            throw new IOException("绑定目录已改变，请刷新工作区");
        }
        Path cursor = root;
        var info = rootInfo;
        if (!path.equals(root)) {
            for (Path part : root.relativize(path)) {
                cursor = cursor.resolve(part);
                info = directory(cursor);
            }
        }
        if (!same(directoryInfo, info)) throw new IOException("当前目录已被替换");
    }

    boolean atRoot() {
        return path.equals(root);
    }

    LocalDirectory navigate(Path target) throws IOException {
        if (target == null || !target.startsWith(root) || !target.equals(target.normalize())
                || !(path.equals(target.getParent()) || target.equals(path.getParent()))) {
            throw new IOException("不能越过绑定根目录");
        }
        if (path.equals(target.getParent())) check();
        return new LocalDirectory(this, target);
    }

    public BasicFileAttributes entry(Path target) throws IOException {
        if (target == null || !path.equals(target.getParent()) || !target.equals(target.normalize())) {
            throw new IOException("目标不在当前目录");
        }
        check();
        return attributes(target);
    }

    public List<Path> list(Path target) throws IOException {
        if (path.equals(target)) check();
        else if (!entry(target).isDirectory()) throw new IOException("目录无效");
        try (var children = Files.list(target)) {
            var items = children.toList();
            if (path.equals(target)) check();
            else entry(target);
            return items;
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    public byte[] readText(Path target, int limit) throws IOException {
        var before = entry(target);
        if (!before.isRegularFile()) throw new IOException("不是普通文件");
        try (var input = Files.newInputStream(target, NOFOLLOW_LINKS)) {
            byte[] bytes = input.readNBytes(limit + 1);
            if (!same(before, entry(target))) throw new IOException("文件已改变");
            return bytes;
        }
    }

    private Path child(String name) throws IOException {
        String base = name.split("\\.", 2)[0].stripTrailing().toUpperCase(Locale.ROOT);
        if (name.isBlank() || !name.equals(name.strip()) || name.endsWith(".")
                || name.matches("(?s).*[\\\\/:*?\"<>|\\p{Cntrl}].*")
                || base.matches("CON|PRN|AUX|NUL|CONIN\\$|CONOUT\\$|CLOCK\\$|(?:COM|LPT)[0-9¹²³]")) {
            throw new IOException("名称为空、包含非法字符或为系统保留名称");
        }
        Path target = path.resolve(name);
        if (!path.equals(target.getParent())) throw new IOException("名称不能包含路径");
        return target;
    }

    void create(String name, boolean text) throws IOException {
        Path target = child(name);
        if (text && !name.toLowerCase(Locale.ROOT).endsWith(".txt")) target = child(name + ".txt");
        check();
        if (text) Files.createFile(target);
        else Files.createDirectory(target);
    }

    BasicFileAttributes deletable(Path target) throws IOException {
        var info = entry(target);
        if (info.isRegularFile() && target.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".txt")) {
            return info;
        }
        if (info.isDirectory()) {
            try (var children = Files.list(target)) {
                if (children.findAny().isEmpty()) return info;
            } catch (UncheckedIOException e) {
                throw e.getCause();
            }
        }
        throw new IOException("只允许删除普通 TXT 或空文件夹");
    }

    void delete(Path target, BasicFileAttributes confirmed) throws IOException {
        var now = deletable(target);
        if (!same(confirmed, now) || confirmed.size() != now.size()
                || !confirmed.lastModifiedTime().equals(now.lastModifiedTime())) {
            throw new IOException("目标已改变，请重新确认");
        }
        Files.delete(target);
    }

    void copy(Path source, BooleanSupplier stopped) throws IOException {
        Path target = child(source.getFileName().toString());
        var original = Files.readAttributes(source, BasicFileAttributes.class, NOFOLLOW_LINKS);
        if (!original.isRegularFile()) throw new IOException("请选择普通文件");
        check();
        if (Files.exists(target, NOFOLLOW_LINKS)) throw new FileAlreadyExistsException(target.toString());
        Path temp = Files.createTempFile(path, ".iws-", ".tmp");
        var initial = entry(temp);
        try {
            try (var in = Files.newInputStream(source, NOFOLLOW_LINKS);
                 var out = Files.newOutputStream(temp, StandardOpenOption.WRITE, NOFOLLOW_LINKS)) {
                byte[] buffer = new byte[65536];
                long total = 0;
                int n;
                while ((n = in.read(buffer)) != -1) {
                    if (stopped.getAsBoolean()) throw new InterruptedIOException("已停止导入");
                    out.write(buffer, 0, n);
                    total += n;
                }
                var end = Files.readAttributes(source, BasicFileAttributes.class, NOFOLLOW_LINKS);
                if (!same(original, end) || total != original.size() || end.size() != total
                        || !original.lastModifiedTime().equals(end.lastModifiedTime())) {
                    throw new IOException("源文件在复制期间发生变化");
                }
            }
            var copied = entry(temp);
            if (!same(initial, copied) || copied.size() != original.size()) throw new IOException("临时文件异常");
            if (stopped.getAsBoolean()) throw new InterruptedIOException("已停止导入");
            Files.move(temp, target);
        } catch (IOException | RuntimeException failure) {
            try {
                if (!same(initial, entry(temp))) throw new IOException("临时文件已被替换");
                Files.delete(temp);
            } catch (IOException cleanup) {
                failure.addSuppressed(cleanup);
                throw new IOException("导入中断，无法安全清理临时文件：" + temp, failure);
            }
            throw failure;
        }
    }
}

