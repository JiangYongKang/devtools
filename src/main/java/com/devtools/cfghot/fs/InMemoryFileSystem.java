package com.devtools.cfghot.fs;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryFileSystem implements CfgHotFileSystem {

    private final Map<String, byte[]> files = new ConcurrentHashMap<>();
    private final Set<String> directories = ConcurrentHashMap.newKeySet();

    @Override
    public boolean exists(Path path) {
        String key = toKey(path);
        return files.containsKey(key) || directories.contains(key);
    }

    @Override
    public boolean isDirectory(Path path) {
        return directories.contains(toKey(path));
    }

    @Override
    public boolean isRegularFile(Path path) {
        return files.containsKey(toKey(path));
    }

    @Override
    public byte[] readAllBytes(Path path) throws IOException {
        byte[] content = files.get(toKey(path));
        if (content == null) {
            throw new IOException("File not found: " + path);
        }
        return content.clone();
    }

    @Override
    public void write(Path path, byte[] content) throws IOException {
        files.put(toKey(path), content.clone());
    }

    @Override
    public void delete(Path path) throws IOException {
        String key = toKey(path);
        if (!files.containsKey(key) && !directories.contains(key)) {
            throw new IOException("File not found: " + path);
        }
        files.remove(key);
        directories.remove(key);
    }

    @Override
    public long size(Path path) throws IOException {
        byte[] content = files.get(toKey(path));
        if (content == null) {
            throw new IOException("File not found: " + path);
        }
        return content.length;
    }

    @Override
    public Path normalize(Path path) {
        return path.normalize();
    }

    @Override
    public Path resolve(Path base, String relative) {
        return base.resolve(relative);
    }

    @Override
    public boolean isChildOf(Path child, Path parent) {
        Path normalizedChild = child.normalize();
        Path normalizedParent = parent.normalize();
        return normalizedChild.startsWith(normalizedParent);
    }

    @Override
    public String getExtension(Path path) {
        String name = path.getFileName().toString();
        int dotIndex = name.lastIndexOf('.');
        if (dotIndex == -1 || dotIndex == name.length() - 1) {
            return "";
        }
        return name.substring(dotIndex);
    }

    public void createDirectory(Path path) {
        directories.add(toKey(path));
    }

    private String toKey(Path path) {
        return path.normalize().toString();
    }
}
