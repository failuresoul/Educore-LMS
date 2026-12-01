package com.educore.lms.admin;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.educore.lms.auth.LoginRequest;
import com.educore.lms.user.RoleName;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class AdminUserControllerIT {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;

    AdminUserControllerIT(MockMvc mockMvc, ObjectMapper objectMapper) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
    }

    @Test
    @WithMockUser(username = "admin@test.educore.local", roles = "ADMIN")
    void listUsers_asAdmin_returns200() throws Exception {
        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    @WithMockUser(username = "teacher@test.educore.local", roles = "TEACHER")
    void listUsers_asTeacher_returns403() throws Exception {
        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(username = "student@test.educore.local", roles = "STUDENT")
    void listUsers_asStudent_returns403() throws Exception {
        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void listUsers_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @WithMockUser(username = "admin@test.educore.local", roles = "ADMIN")
    void adminUserLifecycle_createFilterUpdateDisableSelfDeleteAndDelete_worksEndToEnd() throws Exception {
        CreateUserRequest createRequest = new CreateUserRequest(
                "Grace Hopper",
                "grace.hopper@test.educore.local",
                "SecretPass123",
                Set.of(RoleName.TEACHER)
        );

        MvcResult createResult = mockMvc.perform(post("/api/admin/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createRequest)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/admin/users/")))
                .andExpect(jsonPath("$.fullName").value("Grace Hopper"))
                .andExpect(jsonPath("$.email").value("grace.hopper@test.educore.local"))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.roles", hasItem("TEACHER")))
                .andReturn();

        JsonNode createdBody = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long userId = createdBody.get("id").asLong();

        mockMvc.perform(get("/api/admin/users/{id}", userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId))
                .andExpect(jsonPath("$.email").value("grace.hopper@test.educore.local"));

        mockMvc.perform(get("/api/admin/users")
                        .param("role", "TEACHER")
                        .param("search", "hopper"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].email").value("grace.hopper@test.educore.local"));

        UpdateUserRequest updateRequest = new UpdateUserRequest(
                "Admiral Grace Hopper",
                "admiral.grace@test.educore.local"
        );
        mockMvc.perform(put("/api/admin/users/{id}", userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Admiral Grace Hopper"))
                .andExpect(jsonPath("$.email").value("admiral.grace@test.educore.local"));

        mockMvc.perform(patch("/api/admin/users/{id}/roles", userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateUserRolesRequest(Set.of(RoleName.STUDENT, RoleName.TEACHER))
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", hasItem("STUDENT")))
                .andExpect(jsonPath("$.roles", hasItem("TEACHER")));

        mockMvc.perform(patch("/api/admin/users/{id}/status", userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateUserStatusRequest(false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        LoginRequest disabledLogin = new LoginRequest("admiral.grace@test.educore.local", "SecretPass123");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disabledLogin)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("disabled")));

        mockMvc.perform(delete("/api/admin/users/{id}", userId))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(username = "self.admin@test.educore.local", roles = "ADMIN")
    void deleteUser_adminDeletesSelf_returns400() throws Exception {
        CreateUserRequest createSelf = new CreateUserRequest(
                "Self Admin",
                "self.admin@test.educore.local",
                "SecretPass123",
                Set.of(RoleName.ADMIN)
        );
        MvcResult createResult = mockMvc.perform(post("/api/admin/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createSelf)))
                .andExpect(status().isCreated())
                .andReturn();

        long selfId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(delete("/api/admin/users/{id}", selfId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
