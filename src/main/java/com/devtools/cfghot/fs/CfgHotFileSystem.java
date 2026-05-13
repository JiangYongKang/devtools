package com.devtools.cfghot.fs;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public interface CfgHotFileSystem {

    boolean exists(Path path);

    boolean isDirectory(Path path);

    boolean isRegularFile(Path path);

    byte[] readAllBytes(Path path) throws IOException;

    void write(Path path, byte[] content) throws IOException;

    void delete(Path path) throws IOException;

    long size(Path path) throws IOException;

    Path normalize(Path path);

    Path resolve(Path base, String relative);

    boolean isChildOf(Path child, Path parent);

    String getExtension(Path path);
}
