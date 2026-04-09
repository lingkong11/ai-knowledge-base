package com.ai.kb.service;

import com.ai.kb.dto.CreateKnowledgeBaseRequest;
import com.ai.kb.dto.UpdateKnowledgeBaseRequest;
import com.ai.kb.entity.Category;
import com.ai.kb.entity.KnowledgeBase;
import com.ai.kb.entity.User;
import com.ai.kb.repository.CategoryRepository;
import com.ai.kb.repository.KnowledgeBaseRepository;
import com.ai.kb.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * KnowledgeBaseService 集成测试
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class KnowledgeBaseServiceTest {

    @Autowired private KnowledgeBaseService kbService;
    @Autowired private KnowledgeBaseRepository kbRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private AuthService authService;

    private UUID userId;
    private UUID categoryId;

    @BeforeEach
    void setUp() {
        // 创建测试用户
        var req = new com.ai.kb.dto.RegisterRequest();
        req.setUsername("kbuser" + System.currentTimeMillis());
        req.setPassword("password123");
        req.setEmail("kb@" + System.currentTimeMillis() + ".com");
        var resp = authService.register(req);
        userId = UUID.fromString(resp.getUser().getId());

        // 创建测试分类
        var category = new Category();
        category.setName("测试分类");
        category.setDescription("用于测试");
        category.setCreatedBy(userId);
        category = categoryRepository.save(category);
        categoryId = category.getId();
    }

    @Test
    void create_shouldCreateKnowledgeBase() {
        CreateKnowledgeBaseRequest req = new CreateKnowledgeBaseRequest();
        req.setName("我的知识库");
        req.setDescription("测试描述");
        req.setCategoryId(categoryId);

        var kb = kbService.create(req, userId);

        assertNotNull(kb.getId());
        assertEquals("我的知识库", kb.getName());
        assertEquals("测试描述", kb.getDescription());
        assertEquals(categoryId, kb.getCategoryId());
    }

    @Test
    void create_withDuplicateName_shouldThrow() {
        CreateKnowledgeBaseRequest req = new CreateKnowledgeBaseRequest();
        req.setName("同名知识库");
        req.setDescription("第一次");
        kbService.create(req, userId);

        req.setDescription("第二次");
        RuntimeException ex = assertThrows(RuntimeException.class, () -> kbService.create(req, userId));
        assertTrue(ex.getMessage().contains("已存在"));
    }

    @Test
    void update_shouldModifyKnowledgeBase() {
        // 先创建
        CreateKnowledgeBaseRequest createReq = new CreateKnowledgeBaseRequest();
        createReq.setName("原始名称");
        createReq.setDescription("原始描述");
        var kb = kbService.create(createReq, userId);

        // 再更新
        UpdateKnowledgeBaseRequest updateReq = new UpdateKnowledgeBaseRequest();
        updateReq.setName("新名称");
        updateReq.setDescription("新描述");
        updateReq.setCategoryId(categoryId);

        var updated = kbService.update(kb.getId(), updateReq, userId);

        assertEquals("新名称", updated.getName());
        assertEquals("新描述", updated.getDescription());
    }

    @Test
    void update_withNonOwner_shouldThrow() {
        // 创建知识库
        CreateKnowledgeBaseRequest createReq = new CreateKnowledgeBaseRequest();
        createReq.setName("受保护的知识库");
        var kb = kbService.create(createReq, userId);

        // 创建另一个用户
        var req = new com.ai.kb.dto.RegisterRequest();
        req.setUsername("other" + System.currentTimeMillis());
        req.setPassword("password123");
        req.setEmail("other@" + System.currentTimeMillis() + ".com");
        var otherResp = authService.register(req);
        UUID otherUserId = UUID.fromString(otherResp.getUser().getId());

        // 尝试更新
        UpdateKnowledgeBaseRequest updateReq = new UpdateKnowledgeBaseRequest();
        updateReq.setName("篡改名称");

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> kbService.update(kb.getId(), updateReq, otherUserId));
        assertTrue(ex.getMessage().contains("权限") || ex.getMessage().contains("无权"));
    }

    @Test
    void delete_shouldRemoveKnowledgeBase() {
        CreateKnowledgeBaseRequest req = new CreateKnowledgeBaseRequest();
        req.setName("待删除");
        var kb = kbService.create(req, userId);

        kbService.delete(kb.getId(), userId);

        assertFalse(kbRepository.findById(kb.getId()).isPresent());
    }

    @Test
    void getById_shouldReturnKnowledgeBase() {
        CreateKnowledgeBaseRequest req = new CreateKnowledgeBaseRequest();
        req.setName("查询测试");
        var kb = kbService.create(req, userId);

        var found = kbService.getById(kb.getId());

        assertNotNull(found);
        assertEquals(kb.getId(), found.getId());
        assertEquals("查询测试", found.getName());
    }

    @Test
    void getById_withNonExistent_shouldThrow() {
        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> kbService.getById(UUID.randomUUID()));
        assertTrue(ex.getMessage().contains("不存在"));
    }

    @Test
    void listByOwner_shouldReturnUserKnowledgeBases() {
        // 创建多个知识库
        for (int i = 0; i < 3; i++) {
            CreateKnowledgeBaseRequest req = new CreateKnowledgeBaseRequest();
            req.setName("知识库" + i);
            kbService.create(req, userId);
        }

        var result = kbService.listByOwner(userId, null, org.springframework.data.domain.PageRequest.of(0, 10));

        assertEquals(3, result.getTotalElements());
    }

    @Test
    void search_shouldFilterByKeyword() {
        CreateKnowledgeBaseRequest req1 = new CreateKnowledgeBaseRequest();
        req1.setName("Java编程");
        kbService.create(req1, userId);

        CreateKnowledgeBaseRequest req2 = new CreateKnowledgeBaseRequest();
        req2.setName("Python教程");
        kbService.create(req2, userId);

        var result = kbService.search("Java", org.springframework.data.domain.PageRequest.of(0, 10));

        assertEquals(1, result.getTotalElements());
        assertEquals("Java编程", result.getContent().get(0).getName());
    }
}
