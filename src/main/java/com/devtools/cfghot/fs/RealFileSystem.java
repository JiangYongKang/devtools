package com.devtools.cfghot.fs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class RealFileSystem implements CfgHotFileSystem {

    @Override
    public boolean exists(Path path) {
        return Files.exists(path);
    }

    @Override
    public boolean isDirectory(Path path) {
        return Files.isDirectory(path);
    }

    @Override
    public boolean isRegularFile(Path path) {
        return Files.isRegularFile(path);
    }

    @Override
    public byte[] readAllBytes(Path path) throws IOException {
        return Files.readAllBytes(path);
    }

    @Override
    public void write(Path path, byte[] content) throws IOException {
        Files.write(path, content);
    }

    @Override
    public void delete(Path path) throws IOException {
        Files.delete(path);
    }

    @Override
    public long size(Path path) throws IOException {
        return Files.size(path);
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
}
