package com.whatsapp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.whatsapp.dto.AuthRequest;
import com.whatsapp.dto.UpdateUserRequest;
import com.whatsapp.dto.UserRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthAndUserFlowTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private UserRequest buildUserRequest(String name, String email, String phone, String password) {
        UserRequest req = new UserRequest();
        req.setName(name);
        req.setEmail(email);
        req.setPhone(phone);
        req.setPassword(password);
        return req;
    }

    private String registerAndLogin(String name, String email, String phone, String password) throws Exception {
        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildUserRequest(name, email, phone, password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.password").doesNotExist());

        AuthRequest login = new AuthRequest();
        login.setEmail(email);
        login.setPassword(password);

        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    @Test
    void duplicateEmailOrPhoneReturnsConflict() throws Exception {
        UserRequest first = buildUserRequest("Alice", "alice.test@example.com", "9111111111", "password123");
        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(first)))
                .andExpect(status().isOk());

        UserRequest duplicateEmail = buildUserRequest("Alice Two", "alice.test@example.com", "9222222222", "password123");
        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateEmail)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        UserRequest duplicatePhone = buildUserRequest("Alice Three", "alice3.test@example.com", "9111111111", "password123");
        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicatePhone)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void loginValidationAndBadCredentials() throws Exception {
        AuthRequest empty = new AuthRequest();
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(empty)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());

        AuthRequest wrong = new AuthRequest();
        wrong.setEmail("nobody.test@example.com");
        wrong.setPassword("wrongpass");
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrong)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void userEndpointsHidePasswordsAndEnforceOwnership() throws Exception {
        String aliceToken = registerAndLogin("Alice", "alice.own@example.com", "9333333333", "password123");
        String bobToken = registerAndLogin("Bob", "bob.own@example.com", "9444444444", "password123");

        // Unauthenticated request should fail with 401
        mockMvc.perform(get("/users/me"))
                .andExpect(status().isUnauthorized());

        // Public root endpoint should be accessible
        mockMvc.perform(get("/"))
                .andExpect(status().isOk());

        // /users/me returns current user without password
        MvcResult meResult = mockMvc.perform(get("/users/me")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice.own@example.com"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn();

        long aliceId = objectMapper.readTree(meResult.getResponse().getContentAsString()).get("id").asLong();

        // GET /users/{id} and GET /users do not expose password
        mockMvc.perform(get("/users/" + aliceId)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.password").doesNotExist());

        mockMvc.perform(get("/users")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].password").doesNotExist());

        // PUT /users/me updates name & phone
        UpdateUserRequest update = new UpdateUserRequest();
        update.setName("Alice Updated");
        update.setPhone("9555555555");
        mockMvc.perform(put("/users/me")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice Updated"))
                .andExpect(jsonPath("$.phone").value("9555555555"));

        // Bob cannot delete Alice's account (403 Forbidden)
        mockMvc.perform(delete("/users/" + aliceId)
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        // Deleting non-existent user returns 404
        mockMvc.perform(delete("/users/99999999")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isNotFound());

        // Alice can delete her own account (200 OK)
        mockMvc.perform(delete("/users/" + aliceId)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk());
    }
}
