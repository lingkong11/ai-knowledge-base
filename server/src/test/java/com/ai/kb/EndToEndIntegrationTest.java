package com.ai.kb;

import com.ai.kb.dto.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 端到端集成测试 - 完整业务流程
 * 
 * 覆盖: 注册 → 登录 → 创建知识库 → 上传文档 → 问答
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class EndToEndIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    private String accessToken;
    private String userId;

    @BeforeEach
    void setUp() throws Exception {
        // 1. 注册
        String username = "e2euser" + System.currentTimeMillis();
        RegisterRequest regReq = new RegisterRequest();
        regReq.setUsername(username);
        regReq.setPassword("password123");
        regReq.setEmail("e2e@" + System.currentTimeMillis() + ".com");

        String regResponse = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        accessToken = objectMapper.readTree(regResponse).get("accessToken").asText();
        userId = objectMapper.readTree(regResponse).get("user").get("id").asText();
    }

    @Test
    void fullWorkflow_shouldCompleteSuccessfully() throws Exception {
        // 2. 获取当前用户
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId));

        // 3. 创建知识库
        CreateKnowledgeBaseRequest kbReq = new CreateKnowledgeBaseRequest();
        kbReq.setName("E2E测试知识库");
        kbReq.setDescription("端到端测试");

        String kbResponse = mockMvc.perform(post("/api/knowledge-bases")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(kbReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("E2E测试知识库"))
                .andReturn().getResponse().getContentAsString();

        String kbId = objectMapper.readTree(kbResponse).get("id").asText();

        // 4. 列出知识库
        mockMvc.perform(get("/api/knowledge-bases")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());

        // 5. 上传文档
        MockMultipartFile file = new MockMultipartFile(
                "file", "test.txt", "text/plain", "测试文档内容".getBytes());

        mockMvc.perform(multipart("/api/knowledge-bases/" + kbId + "/documents")
                        .file(file)
                        .param("title", "测试文档")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("测试文档"));

        // 6. 列出文档
        mockMvc.perform(get("/api/knowledge-bases/" + kbId + "/documents")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // 7. 查询知识库（RAG）
        QueryRequest queryReq = new QueryRequest();
        queryReq.setQuestion("测试问题");
        queryReq.setKnowledgeBaseId(kbId);

        mockMvc.perform(post("/api/chat/query")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(queryReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").exists());
    }

    @Test
    void permissionWorkflow_shouldWorkCorrectly() throws Exception {
        // 创建知识库
        CreateKnowledgeBaseRequest kbReq = new CreateKnowledgeBaseRequest();
        kbReq.setName("权限测试库");

        String kbResponse = mockMvc.perform(post("/api/knowledge-bases")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(kbReq)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String kbId = objectMapper.readTree(kbResponse).get("id").asText();

        // 查看权限列表
        mockMvc.perform(get("/api/knowledge-bases/" + kbId + "/permissions")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void categoryWorkflow_shouldWorkCorrectly() throws Exception {
        // 创建分类
        CategoryRequest catReq = new CategoryRequest();
        catReq.setName("E2E分类" + System.currentTimeMillis());
        catReq.setDescription("测试分类");

        String catResponse = mockMvc.perform(post("/api/categories")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(catReq)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String catId = objectMapper.readTree(catResponse).get("id").asText();

        // 列出分类
        mockMvc.perform(get("/api/categories")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // 使用分类创建知识库
        CreateKnowledgeBaseRequest kbReq = new CreateKnowledgeBaseRequest();
        kbReq.setName("带分类的知识库");
        kbReq.setCategoryId(catId);

        mockMvc.perform(post("/api/knowledge-bases")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(kbReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryId").value(catId));
    }

    @Test
    void unauthorizedAccess_shouldReturn401() throws Exception {
        // 未授权访问
        mockMvc.perform(get("/api/knowledge-bases"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/knowledge-bases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidToken_shouldReturn401() throws Exception {
        mockMvc.perform(get("/api/knowledge-bases")
                        .header("Authorization", "Bearer invalid.token.here"))
                .andExpect(status().isUnauthorized());
    }
}
