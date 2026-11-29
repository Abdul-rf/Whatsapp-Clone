package com.whatsapp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.whatsapp.dto.AuthRequest;
import com.whatsapp.dto.UserRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MediaAndDocsTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${app.media.upload-dir:uploads}")
    private String uploadDir;

    @Value("${app.jwt.key-store-path:keys/jwt-keypair.properties}")
    private String keyStorePath;

    private final List<String> uploadedFiles = new ArrayList<>();

    @AfterEach
    void cleanUploadedFiles() throws Exception {
        Path root = Paths.get(uploadDir).toAbsolutePath().normalize();
        for (String fileName : uploadedFiles) {
            Files.deleteIfExists(root.resolve(fileName));
        }
        uploadedFiles.clear();
    }

    private String registerAndLogin() throws Exception {
        UserRequest req = new UserRequest();
        req.setName("Media Tester");
        req.setEmail("media.test@example.com");
        req.setPhone("5111111111");
        req.setPassword("password123");

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        AuthRequest login = new AuthRequest();
        login.setEmail("media.test@example.com");
        login.setPassword("password123");

        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    @Test
    void uploadAndServeMediaValidatesTypeAndAuth() throws Exception {
        byte[] sampleBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        MockMultipartFile imageFile = new MockMultipartFile(
                "file",
                "avatar.png",
                "image/png",
                sampleBytes
        );

        // Unauthenticated upload rejected -> 401
        mockMvc.perform(multipart("/media/upload").file(imageFile))
                .andExpect(status().isUnauthorized());

        String token = registerAndLogin();

        // Valid upload succeeds and returns stored filename & URL
        MvcResult uploadResult = mockMvc.perform(multipart("/media/upload")
                        .file(imageFile)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileName").isNotEmpty())
                .andExpect(jsonPath("$.url").value(containsString("/media/")))
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.size").value(sampleBytes.length))
                .andReturn();

        String fileName = objectMapper.readTree(uploadResult.getResponse().getContentAsString())
                .get("fileName").asText();
        uploadedFiles.add(fileName);

        // Serving uploaded file returns identical bytes
        MvcResult downloadResult = mockMvc.perform(get("/media/" + fileName)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andReturn();

        assertArrayEquals(sampleBytes, downloadResult.getResponse().getContentAsByteArray());

        // Unsupported file type rejected -> 400
        MockMultipartFile htmlFile = new MockMultipartFile(
                "file",
                "evil.html",
                "text/html",
                "<script>alert(1)</script>".getBytes()
        );
        mockMvc.perform(multipart("/media/upload")
                        .file(htmlFile)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        // Missing file -> 404
        mockMvc.perform(get("/media/nonexistent-file.png")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void openApiDocsAndPersistentKeystoreAreAvailable() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/auth/login")))
                .andExpect(content().string(containsString("/chats/private")))
                .andExpect(content().string(containsString("/media/upload")));

        Path keyFile = Paths.get(keyStorePath).toAbsolutePath().normalize();
        assertTrue(Files.exists(keyFile));
    }
}
