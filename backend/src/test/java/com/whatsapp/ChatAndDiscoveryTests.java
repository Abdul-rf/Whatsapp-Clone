package com.whatsapp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.whatsapp.dto.AddParticipantsRequest;
import com.whatsapp.dto.AuthRequest;
import com.whatsapp.dto.ContactSyncRequest;
import com.whatsapp.dto.GroupChatRequest;
import com.whatsapp.dto.PrivateChatRequest;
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

import java.util.List;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ChatAndDiscoveryTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private record UserSession(long id, String token) {}

    private UserSession registerAndLogin(String name, String email, String phone) throws Exception {
        UserRequest req = new UserRequest();
        req.setName(name);
        req.setEmail(email);
        req.setPhone(phone);
        req.setPassword("password123");

        MvcResult regResult = mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();

        long userId = objectMapper.readTree(regResult.getResponse().getContentAsString()).get("id").asLong();

        AuthRequest login = new AuthRequest();
        login.setEmail(email);
        login.setPassword("password123");

        MvcResult authResult = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();

        String token = objectMapper.readTree(authResult.getResponse().getContentAsString()).get("token").asText();
        return new UserSession(userId, token);
    }

    @Test
    void profileUpdateAndContactDiscovery() throws Exception {
        UserSession alice = registerAndLogin("Alice Discovery", "alice.disc@example.com", "8111111111");
        UserSession bob = registerAndLogin("Bob Builder", "bob.disc@example.com", "8222222222");

        // Default about is populated
        mockMvc.perform(get("/users/me")
                        .header("Authorization", "Bearer " + alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.about").value("Hey there! I am using WhatsApp."))
                .andExpect(jsonPath("$.online").value(false));

        // Update profile with about & picture URL
        UpdateUserRequest update = new UpdateUserRequest();
        update.setName("Alice Discovery");
        update.setPhone("8111111111");
        update.setAbout("Available for chat");
        update.setProfilePictureUrl("https://example.com/alice.png");

        mockMvc.perform(put("/users/me")
                        .header("Authorization", "Bearer " + alice.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.about").value("Available for chat"))
                .andExpect(jsonPath("$.profilePictureUrl").value("https://example.com/alice.png"));

        // Search excludes caller and finds Bob
        mockMvc.perform(get("/users/search")
                        .param("query", "Builder")
                        .header("Authorization", "Bearer " + alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem((int) bob.id())))
                .andExpect(jsonPath("$[*].id", not(hasItem((int) alice.id()))));

        // Contact sync matches Bob and excludes Alice even if Alice's phone is sent
        ContactSyncRequest syncRequest = new ContactSyncRequest();
        syncRequest.setPhones(List.of("8111111111", "8222222222", "8999999999"));

        mockMvc.perform(post("/users/contacts/sync")
                        .header("Authorization", "Bearer " + alice.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(syncRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(bob.id()));
    }

    @Test
    void privateChatDeduplicatesAndRejectsSelfChat() throws Exception {
        UserSession alice = registerAndLogin("Alice Chat", "alice.chat@example.com", "8333333333");
        UserSession bob = registerAndLogin("Bob Chat", "bob.chat@example.com", "8444444444");

        // Self chat rejected with 400
        PrivateChatRequest selfReq = new PrivateChatRequest();
        selfReq.setTargetUserId(alice.id());
        mockMvc.perform(post("/chats/private")
                        .header("Authorization", "Bearer " + alice.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(selfReq)))
                .andExpect(status().isBadRequest());

        // Alice opens private chat with Bob
        PrivateChatRequest req1 = new PrivateChatRequest();
        req1.setTargetUserId(bob.id());
        MvcResult chat1Result = mockMvc.perform(post("/chats/private")
                        .header("Authorization", "Bearer " + alice.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.group").value(false))
                .andExpect(jsonPath("$.participants", hasSize(2)))
                .andReturn();

        long chatId = objectMapper.readTree(chat1Result.getResponse().getContentAsString()).get("id").asLong();

        // Bob opens private chat with Alice -> returns same chatId
        PrivateChatRequest req2 = new PrivateChatRequest();
        req2.setTargetUserId(alice.id());
        mockMvc.perform(post("/chats/private")
                        .header("Authorization", "Bearer " + bob.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(chatId));
    }

    @Test
    void groupChatCreationPermissionsAndParticipantManagement() throws Exception {
        UserSession alice = registerAndLogin("Alice Group", "alice.grp@example.com", "8555555555");
        UserSession bob = registerAndLogin("Bob Group", "bob.grp@example.com", "8666666666");
        UserSession carol = registerAndLogin("Carol Group", "carol.grp@example.com", "8777777777");

        GroupChatRequest groupReq = new GroupChatRequest();
        groupReq.setChatName("Project Team");
        groupReq.setParticipantIds(List.of(bob.id()));

        MvcResult createResult = mockMvc.perform(post("/chats/group")
                        .header("Authorization", "Bearer " + alice.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(groupReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.group").value(true))
                .andExpect(jsonPath("$.chatName").value("Project Team"))
                .andExpect(jsonPath("$.participants", hasSize(2)))
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long chatId = createdJson.get("id").asLong();

        // Carol (not a participant) cannot view the group -> 403
        mockMvc.perform(get("/chats/" + chatId)
                        .header("Authorization", "Bearer " + carol.token()))
                .andExpect(status().isForbidden());

        // Bob (MEMBER, not ADMIN) cannot add Carol -> 403
        AddParticipantsRequest addCarol = new AddParticipantsRequest();
        addCarol.setParticipantIds(List.of(carol.id()));
        mockMvc.perform(post("/chats/" + chatId + "/participants")
                        .header("Authorization", "Bearer " + bob.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(addCarol)))
                .andExpect(status().isForbidden());

        // Alice (ADMIN) adds Carol -> 200 and 3 participants
        mockMvc.perform(post("/chats/" + chatId + "/participants")
                        .header("Authorization", "Bearer " + alice.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(addCarol)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participants", hasSize(3)));

        // Carol can now list her chats and see "Project Team"
        mockMvc.perform(get("/chats")
                        .header("Authorization", "Bearer " + carol.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem((int) chatId)));

        // Carol can leave the group (remove self) -> 200
        mockMvc.perform(delete("/chats/" + chatId + "/participants/" + carol.id())
                        .header("Authorization", "Bearer " + carol.token()))
                .andExpect(status().isOk());

        // Alice (ADMIN) can remove Bob -> 200
        mockMvc.perform(delete("/chats/" + chatId + "/participants/" + bob.id())
                        .header("Authorization", "Bearer " + alice.token()))
                .andExpect(status().isOk());
    }
}
