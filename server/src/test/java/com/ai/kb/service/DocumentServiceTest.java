package com.ai.kb.service;

import com.ai.kb.dto.CreateKnowledgeBaseRequest;
import com.ai.kb.dto.DocumentUploadRequest;
import com.ai.kb.dto.RegisterRequest;
import com.ai.kb.entity.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * DocumentService 集成测试
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DocumentServiceTest {

    @Autowired private DocumentService documentService;
    @Autowired private KnowledgeBaseService kbService;
    @Autowired private AuthService authService;

    private UUID userId;
    private UUID kbId;

    @BeforeEach
    void setUp() {
        // 创建测试用户
        RegisterRequest req = new RegisterRequest();
        req.setUsername("docuser" + System.currentTimeMillis());
        req.setPassword("password123");
        req.setEmail("doc@" + System.currentTimeMillis() + ".com");
        var resp = authService.register(req);
        userId = UUID.fromString(resp.getUser().getId());

        // 创建知识库
        CreateKnowledgeBaseRequest kbReq = new CreateKnowledgeBaseRequest();
        kbReq.setName("文档测试库");
        var kb = kbService.create(kbReq, userId);
        kbId = kb.getId();
    }

    @Test
    void upload_shouldCreateDocument() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "test.txt", "text/plain", "Hello World".getBytes());

        DocumentUploadRequest uploadReq = new DocumentUploadRequest();
        uploadReq.setFile(file);
        uploadReq.setTitle("测试文档");

        var doc = documentService.upload(kbId, uploadReq, userId);

        assertNotNull(doc.getId());
        assertEquals("测试文档", doc.getTitle());
        assertEquals("test.txt", doc.getFileName());
        assertEquals(Document.Status.PENDING, doc.getStatus());
        assertEquals(kbId, doc.getKnowledgeBaseId());
    }

    @Test
    void upload_withEmptyFile_shouldThrow() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "empty.txt", "text/plain", new byte[0]);

        DocumentUploadRequest uploadReq = new DocumentUploadRequest();
        uploadReq.setFile(file);

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> documentService.upload(kbId, uploadReq, userId));
        assertTrue(ex.getMessage().contains("空") || ex.getMessage().contains("大小"));
    }

    @Test
    void getById_shouldReturnDocument() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "find.txt", "text/plain", "Content".getBytes());

        DocumentUploadRequest uploadReq = new DocumentUploadRequest();
        uploadReq.setFile(file);
        uploadReq.setTitle("查找测试");
        var created = documentService.upload(kbId, uploadReq, userId);

        var found = documentService.getById(created.getId());

        assertNotNull(found);
        assertEquals(created.getId(), found.getId());
        assertEquals("查找测试", found.getTitle());
    }

    @Test
    void getById_withNonExistent_shouldThrow() {
        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> documentService.getById(UUID.randomUUID()));
        assertTrue(ex.getMessage().contains("不存在"));
    }

    @Test
    void listByKnowledgeBase_shouldReturnDocuments() {
        // 上传多个文档
        for (int i = 0; i < 3; i++) {
            MockMultipartFile file = new MockMultipartFile(
                    "file", "doc" + i + ".txt", "text/plain", ("Content " + i).getBytes());
            DocumentUploadRequest uploadReq = new DocumentUploadRequest();
            uploadReq.setFile(file);
            uploadReq.setTitle("文档" + i);
            documentService.upload(kbId, uploadReq, userId);
        }

        var docs = documentService.listByKnowledgeBase(kbId, userId);

        assertEquals(3, docs.size());
    }

    @Test
    void delete_shouldRemoveDocument() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "delete.txt", "text/plain", "Delete me".getBytes());

        DocumentUploadRequest uploadReq = new DocumentUploadRequest();
        uploadReq.setFile(file);
        uploadReq.setTitle("待删除");
        var doc = documentService.upload(kbId, uploadReq, userId);

        documentService.delete(doc.getId(), userId);

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> documentService.getById(doc.getId()));
        assertTrue(ex.getMessage().contains("不存在"));
    }

    @Test
    void delete_withNonOwner_shouldThrow() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "protected.txt", "text/plain", "Protected".getBytes());

        DocumentUploadRequest uploadReq = new DocumentUploadRequest();
        uploadReq.setFile(file);
        uploadReq.setTitle("受保护");
        var doc = documentService.upload(kbId, uploadReq, userId);

        // 创建另一个用户
        RegisterRequest req = new RegisterRequest();
        req.setUsername("other" + System.currentTimeMillis());
        req.setPassword("password123");
        req.setEmail("other@" + System.currentTimeMillis() + ".com");
        var otherResp = authService.register(req);
        UUID otherUserId = UUID.fromString(otherResp.getUser().getId());

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> documentService.delete(doc.getId(), otherUserId));
        assertTrue(ex.getMessage().contains("权限"));
    }

    @Test
    void updateStatus_shouldChangeStatus() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "status.txt", "text/plain", "Status".getBytes());

        DocumentUploadRequest uploadReq = new DocumentUploadRequest();
        uploadReq.setFile(file);
        uploadReq.setTitle("状态测试");
        var doc = documentService.upload(kbId, uploadReq, userId);

        documentService.updateStatus(doc.getId(), Document.Status.PROCESSING);

        var updated = documentService.getById(doc.getId());
        assertEquals(Document.Status.PROCESSING, updated.getStatus());
    }

    @Test
    void updateChunkCount_shouldSetCount() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "chunks.txt", "text/plain", "Chunks".getBytes());

        DocumentUploadRequest uploadReq = new DocumentUploadRequest();
        uploadReq.setFile(file);
        uploadReq.setTitle("切片测试");
        var doc = documentService.upload(kbId, uploadReq, userId);

        documentService.updateChunkCount(doc.getId(), 10);

        var updated = documentService.getById(doc.getId());
        assertEquals(10, updated.getChunkCount());
    }
}
