package com.ai.kb.knowledge.infrastructure;

import com.ai.kb.knowledge.domain.BinaryFileStore;
import com.ai.kb.shared.domain.BusinessConstants;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class LocalFileStore implements BinaryFileStore {

    private final Path root;

    public LocalFileStore(String rootDir) {
        this.root = Path.of(rootDir);
    }

    @Override
    public String save(String tenantId, String kbId, String docId, String fileName, byte[] bytes) {
        String safeName = safeFileName(fileName);
        Path directory = root.resolve(tenantId).resolve(kbId).resolve(docId);
        try {
            Files.createDirectories(directory);
            Files.write(directory.resolve(safeName), bytes);
        } catch (IOException e) {
            throw new IllegalStateException(BusinessConstants.ERR_FILE_STORAGE, e);
        }
        return tenantId + "/" + kbId + "/" + docId + "/" + safeName;
    }

    private String safeFileName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException(BusinessConstants.ERR_FILE_INVALID);
        }
        String candidate = name.replace('\\', '/');
        while (candidate.startsWith("../")) {
            candidate = candidate.substring(3);
        }
        candidate = candidate.substring(candidate.lastIndexOf('/') + 1);
        if (candidate.isBlank() || ".".equals(candidate) || "..".equals(candidate)
                || name.startsWith("/")) {
            throw new IllegalArgumentException(BusinessConstants.ERR_FILE_INVALID);
        }
        return candidate.replaceAll("[\\\\/:*?\"<>|]", "_").replace(' ', '_');
    }
}
