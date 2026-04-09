package com.ai.kb.service;

import com.ai.kb.dto.CategoryRequest;
import com.ai.kb.dto.RegisterRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * CategoryService 集成测试
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CategoryServiceTest {

    @Autowired private CategoryService categoryService;
    @Autowired private AuthService authService;

    private UUID userId;

    @BeforeEach
    void setUp() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("catuser" + System.currentTimeMillis());
        req.setPassword("password123");
        req.setEmail("cat@" + System.currentTimeMillis() + ".com");
        var resp = authService.register(req);
        userId = UUID.fromString(resp.getUser().getId());
    }

    @Test
    void create_shouldCreateCategory() {
        CategoryRequest req = new CategoryRequest();
        req.setName("技术文档");
        req.setDescription("技术相关");

        var cat = categoryService.create(req, userId);

        assertNotNull(cat.getId());
        assertEquals("技术文档", cat.getName());
        assertEquals("技术相关", cat.getDescription());
        assertEquals(userId, cat.getCreatedBy());
    }

    @Test
    void create_withDuplicateName_shouldThrow() {
        CategoryRequest req = new CategoryRequest();
        req.setName("唯一分类");
        categoryService.create(req, userId);

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> categoryService.create(req, userId));
        assertTrue(ex.getMessage().contains("已存在"));
    }

    @Test
    void update_shouldModifyCategory() {
        CategoryRequest createReq = new CategoryRequest();
        createReq.setName("原始名称");
        var cat = categoryService.create(createReq, userId);

        CategoryRequest updateReq = new CategoryRequest();
        updateReq.setName("新名称");
        updateReq.setDescription("新描述");

        var updated = categoryService.update(cat.getId(), updateReq);

        assertEquals("新名称", updated.getName());
        assertEquals("新描述", updated.getDescription());
    }

    @Test
    void delete_shouldRemoveCategory() {
        CategoryRequest req = new CategoryRequest();
        req.setName("待删除");
        var cat = categoryService.create(req, userId);

        categoryService.delete(cat.getId());

        assertNull(categoryService.getById(cat.getId()));
    }

    @Test
    void getById_shouldReturnCategory() {
        CategoryRequest req = new CategoryRequest();
        req.setName("查询测试");
        var cat = categoryService.create(req, userId);

        var found = categoryService.getById(cat.getId());

        assertNotNull(found);
        assertEquals(cat.getId(), found.getId());
    }

    @Test
    void listAll_shouldReturnAllCategories() {
        categoryService.create(createReq("分类A"), userId);
        categoryService.create(createReq("分类B"), userId);
        categoryService.create(createReq("分类C"), userId);

        var cats = categoryService.listAll();

        assertTrue(cats.size() >= 3);
    }

    @Test
    void search_shouldFilterByKeyword() {
        categoryService.create(createReq("Java开发"), userId);
        categoryService.create(createReq("Python开发"), userId);
        categoryService.create(createReq("产品设计"), userId);

        var result = categoryService.search("开发", null);

        assertEquals(2, result.getTotalElements());
    }

    private CategoryRequest createReq(String name) {
        CategoryRequest req = new CategoryRequest();
        req.setName(name + System.currentTimeMillis());
        return req;
    }
}
