package com.ai.kb.knowledge.infrastructure;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;

class LocalFileStoreExtraTest {

    @TempDir
    Path root;

    @Test
    void blankNameRejected() {
        LocalFileStore store = new LocalFileStore(root.toString());
        assertThrows(IllegalArgumentException.class,
                () -> store.save("t1", "kb1", "doc1", "  ", new byte[]{1}));
    }

    @Test
    void writeFailureBecomesIllegalState() throws Exception {
        Path file = root.resolve("not-a-directory");
        Files.writeString(file, "x");
        LocalFileStore store = new LocalFileStore(file.toString());

        assertThrows(IllegalStateException.class,
                () -> store.save("t1", "kb1", "doc1", "a.txt", new byte[]{1}));
    }
}
