package com.ai.kb.knowledge.infrastructure;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalFileStoreTest {

    @TempDir
    Path root;

    @Test
    void savesUnderTenantKbDocAndSanitizesName() throws Exception {
        LocalFileStore store = new LocalFileStore(root.toString());

        String key = store.save("t1", "kb-1", "doc-1", "../a b.txt", "hi".getBytes(StandardCharsets.UTF_8));

        assertEquals("t1/kb-1/doc-1/a_b.txt", key);
        Path saved = root.resolve(key);
        assertTrue(Files.exists(saved));
        assertEquals("hi", Files.readString(saved));
    }

    @Test
    void rejectsAbsoluteOrTraversalFileName() {
        LocalFileStore store = new LocalFileStore(root.toString());

        assertThrows(IllegalArgumentException.class,
                () -> store.save("t1", "kb-1", "doc-1", "..", new byte[]{1}));
        assertThrows(IllegalArgumentException.class,
                () -> store.save("t1", "kb-1", "doc-1", "/etc/passwd", new byte[]{1}));
    }
}
