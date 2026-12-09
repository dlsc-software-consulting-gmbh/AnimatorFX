package com.dlsc.animatorfx.editor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EditorSessionLockTest {
    @TempDir
    Path directory;

    @Test
    void preventsConcurrentAccessAndReleasesOnClose() throws IOException {
        Path lockFile = directory.resolve("session").resolve("editor.lock");
        try (var lock = EditorSessionLock.acquire(lockFile)) {
            assertThrows(IOException.class, () -> EditorSessionLock.acquire(lockFile));
        }
        try (var lock = EditorSessionLock.acquire(lockFile)) {
            assertNotNull(lock);
        }
    }
}
