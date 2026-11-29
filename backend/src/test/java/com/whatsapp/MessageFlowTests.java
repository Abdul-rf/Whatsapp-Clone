package com.whatsapp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.whatsapp.dto.AuthRequest;
import com.whatsapp.dto.PrivateChatRequest;
import com.whatsapp.dto.SendMessageRequest;
import com.whatsapp.dto.UserRequest;
import com.whatsapp.entity.MessageType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MessageFlowTests {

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

    private long createPrivateChat(String token, long targetUserId) throws Exception {
        PrivateChatRequest req = new PrivateChatRequest();
        req.setTargetUserId(targetUserId);

        MvcResult result = mockMvc.perform(post("/chats/private")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void sendPaginateReplyReadAndDeleteMessages() throws Exception {
        UserSession alice = registerAndLogin("Alice Msg", "alice.msg@example.com", "7111111111");
        UserSession bob = registerAndLogin("Bob Msg", "bob.msg@example.com", "7222222222");
        UserSession carol = registerAndLogin("Carol Msg", "carol.msg@example.com", "7333333333");

        long aliceBobChat = createPrivateChat(alice.token(), bob.id());
        long aliceCarolChat = createPrivateChat(alice.token(), carol.id());

        // Validation: empty TEXT message -> 400
        SendMessageRequest emptyText = new SendMessageRequest();
        emptyText.setContent("   ");
        mockMvc.perform(post("/chats/" + aliceBobChat + "/messages")
                        .header("Authorization", "Bearer " + alice.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(emptyText)))
                .andExpect(status().isBadRequest());

        // Validation: IMAGE message without mediaUrl -> 400
        SendMessageRequest missingMedia = new SendMessageRequest();
        missingMedia.setMessageType(MessageType.IMAGE);
        mockMvc.perform(post("/chats/" + aliceBobChat + "/messages")
                        .header("Authorization", "Bearer " + alice.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(missingMedia)))
                .andExpect(status().isBadRequest());

        // Non-participant Carol cannot send or read in Alice-Bob chat -> 403
        SendMessageRequest validText = new SendMessageRequest();
        validText.setContent("Intruder");
        mockMvc.perform(post("/chats/" + aliceBobChat + "/messages")
                        .header("Authorization", "Bearer " + carol.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validText)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/chats/" + aliceBobChat + "/messages")
                        .header("Authorization", "Bearer " + carol.token()))
                .andExpect(status().isForbidden());

        // Alice sends message 1
        SendMessageRequest msg1 = new SendMessageRequest();
        msg1.setContent("Hello Bob!");
        MvcResult msg1Result = mockMvc.perform(post("/chats/" + aliceBobChat + "/messages")
                        .header("Authorization", "Bearer " + alice.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(msg1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SENT"))
                .andExpect(jsonPath("$.content").value("Hello Bob!"))
                .andReturn();
        long msg1Id = objectMapper.readTree(msg1Result.getResponse().getContentAsString()).get("id").asLong();

        // Alice sends message 2 (reply to message 1)
        SendMessageRequest msg2 = new SendMessageRequest();
        msg2.setContent("How are you?");
        msg2.setReplyToMessageId(msg1Id);
        mockMvc.perform(post("/chats/" + aliceBobChat + "/messages")
                        .header("Authorization", "Bearer " + alice.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(msg2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replyToMessageId").value(msg1Id));

        // Cross-chat reply rejected -> 400
        SendMessageRequest crossChatReply = new SendMessageRequest();
        crossChatReply.setContent("Cross chat");
        crossChatReply.setReplyToMessageId(msg1Id);
        mockMvc.perform(post("/chats/" + aliceCarolChat + "/messages")
                        .header("Authorization", "Bearer " + alice.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(crossChatReply)))
                .andExpect(status().isBadRequest());

        // Alice sends message 3 (IMAGE)
        SendMessageRequest msg3 = new SendMessageRequest();
        msg3.setMessageType(MessageType.IMAGE);
        msg3.setMediaUrl("https://example.com/photo.jpg");
        msg3.setContent("Check this out");
        mockMvc.perform(post("/chats/" + aliceBobChat + "/messages")
                        .header("Authorization", "Bearer " + alice.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(msg3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageType").value("IMAGE"));

        // Paginated history (page 0, size 2 -> newest 2 messages, totalElements = 3, last = false)
        mockMvc.perform(get("/chats/" + aliceBobChat + "/messages")
                        .param("page", "0")
                        .param("size", "2")
                        .header("Authorization", "Bearer " + bob.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].messageType").value("IMAGE"))
                .andExpect(jsonPath("$.content[1].content").value("How are you?"))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.last").value(false));

        // Bob sees unreadCount = 3 and lastMessage on GET /chats
        mockMvc.perform(get("/chats/" + aliceBobChat)
                        .header("Authorization", "Bearer " + bob.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(3))
                .andExpect(jsonPath("$.lastMessage.messageType").value("IMAGE"));

        // Bob marks chat as read -> 3 messages updated, unreadCount becomes 0, status becomes READ
        mockMvc.perform(patch("/chats/" + aliceBobChat + "/messages/read")
                        .header("Authorization", "Bearer " + bob.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedCount").value(3));

        mockMvc.perform(get("/chats/" + aliceBobChat)
                        .header("Authorization", "Bearer " + bob.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));

        mockMvc.perform(get("/chats/" + aliceBobChat + "/messages")
                        .param("page", "0")
                        .param("size", "1")
                        .header("Authorization", "Bearer " + alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("READ"));

        // Bob cannot delete Alice's message -> 403
        mockMvc.perform(delete("/messages/" + msg1Id)
                        .header("Authorization", "Bearer " + bob.token()))
                .andExpect(status().isForbidden());

        // Alice soft-deletes her message -> deleted=true, content=null
        mockMvc.perform(delete("/messages/" + msg1Id)
                        .header("Authorization", "Bearer " + alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(true))
                .andExpect(jsonPath("$.content").value(nullValue()));
    }
}
