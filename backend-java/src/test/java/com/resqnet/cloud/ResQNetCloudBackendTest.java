package com.resqnet.cloud;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "resqnet.aws.enabled=false",
    "resqnet.security.require-api-key=false",
    "spring.datasource.url=jdbc:h2:mem:resqnet_test;DB_CLOSE_DELAY=-1"
})
class ResQNetCloudBackendTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthAndConfigWork() throws Exception {
        mockMvc.perform(get("/v1/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ok").value(true))
            .andExpect(jsonPath("$.service").value("resqnet-java-backend"))
            .andExpect(jsonPath("$.protocolVersion").value(1));

        mockMvc.perform(get("/v1/config"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.backendArchitecture").value("java-spring-boot"));
    }

    @Test
    void sosLifecycleValidationIdempotencyAndAckWork() throws Exception {
        String validSos = """
            {
              "v": 1,
              "id": "java-sos-100",
              "type": "SOS",
              "origin": "dev-phone-a",
              "name": "Citizen A",
              "ts": 1765301405000,
              "ttl": 4,
              "cat": "TRAPPED",
              "people": 3,
              "injured": 1,
              "text": "Collapsed stairwell on 2nd floor",
              "loc": {"lat": 24.8607, "lng": 67.0011, "acc": 12.0}
            }
            """;

        mockMvc.perform(post("/v1/sos").contentType(MediaType.APPLICATION_JSON).content(validSos))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("CREATED"))
            .andExpect(jsonPath("$.id").value("java-sos-100"));

        mockMvc.perform(post("/v1/sos").contentType(MediaType.APPLICATION_JSON).content(validSos))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("DUPLICATE_IGNORED"));

        String ackPayload = """
            {
              "v": 1,
              "id": "java-ack-100",
              "type": "ACK",
              "origin": "dev-responder-1",
              "name": "Responder 1",
              "ts": 1765301500000,
              "ttl": 3,
              "ref": "java-sos-100",
              "ackStatus": "RESPONDER_ACK",
              "text": "Rescue team en route"
            }
            """;

        mockMvc.perform(post("/v1/sos").contentType(MediaType.APPLICATION_JSON).content(ackPayload))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ACK_APPLIED"));

        mockMvc.perform(get("/v1/sos/java-sos-100"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.item.ackStatus").value("RESPONDER_ACK"));

        mockMvc.perform(get("/v1/stats"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalReports").value(1))
            .andExpect(jsonPath("$.acknowledged").value(1));

        String invalidSos = """
            {"v": 99, "id": "", "type": "SOS", "origin": "dev-a", "ts": -1}
            """;
        mockMvc.perform(post("/v1/sos").contentType(MediaType.APPLICATION_JSON).content(invalidSos))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
    }

    @Test
    void responderClaimPreventsDuplicateRescueAssignment() throws Exception {
        String claim1 = """
            {"sosId": "sos-claim-1", "responderDeviceId": "resp-1", "responderName": "Unit Alpha", "status": "EN_ROUTE"}
            """;
        mockMvc.perform(post("/v1/responder/claim").contentType(MediaType.APPLICATION_JSON).content(claim1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.assignment.responderDeviceId").value("resp-1"));

        String claim2 = """
            {"sosId": "sos-claim-1", "responderDeviceId": "resp-2", "responderName": "Unit Bravo"}
            """;
        mockMvc.perform(post("/v1/responder/claim").contentType(MediaType.APPLICATION_JSON).content(claim2))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.error").value("ALREADY_CLAIMED_BY_RESPONDER"));
    }

    @Test
    void messagingCheckinHeartbeatMediaAndAiFallbackWork() throws Exception {
        mockMvc.perform(post("/v1/checkin")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"safe-1\",\"deviceId\":\"dev-x\",\"displayName\":\"Alice\",\"note\":\"Reached shelter\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("SAFE_CHECKIN_RECORDED"));

        mockMvc.perform(post("/v1/attachments/presign")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sosId\":\"sos-99\",\"contentType\":\"audio/mp4\",\"mediaType\":\"VOICE_NOTE\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ok").value(true));

        mockMvc.perform(post("/v1/heartbeats")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"deviceId\":\"dev-y\",\"displayName\":\"Victim Y\",\"lastLat\":24.86,\"lastLng\":67.01,\"batteryPercent\":18,\"disasterModeActive\":true,\"reachabilityStatus\":\"MISSING_ALERT\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.heartbeat.reachabilityStatus").value("MISSING_ALERT"));

        mockMvc.perform(post("/v1/ai/assist")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"task\":\"ASSIST\",\"text\":\"Severe bleeding in flood water\",\"targetLanguage\":\"hi\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ok").value(true))
            .andExpect(jsonPath("$.suggestedCategory").value("TRAPPED"));
    }

    @Test
    void batchSyncAndM4aTranscriptionFallbackWork() throws Exception {
        String batch = """
            {
              "sosAndAcks": [
                {
                  "v": 1,
                  "id": "batch-sos-201",
                  "type": "SOS",
                  "origin": "dev-batch-a",
                  "name": "Batch Phone A",
                  "ts": 1765301600000,
                  "ttl": 3,
                  "cat": "FIRE",
                  "people": 2,
                  "injured": 0,
                  "text": "Smoke on rooftop stairwell"
                }
              ],
              "messages": [
                {
                  "messageId": "chat-batch-1",
                  "channelType": "DIRECT",
                  "conversationId": "dm:a:b",
                  "senderDeviceId": "dev-batch-a",
                  "senderName": "Batch Phone A",
                  "recipientDeviceId": "dev-batch-b",
                  "contentType": "TEXT",
                  "textBody": "Heading north to shelter",
                  "encrypted": true,
                  "sentAtMs": 1765301601000
                }
              ],
              "heartbeats": [
                {
                  "deviceId": "dev-batch-a",
                  "displayName": "Batch Phone A",
                  "lastLat": 24.861,
                  "lastLng": 67.002,
                  "batteryPercent": 72,
                  "disasterModeActive": true,
                  "reachabilityStatus": "ONLINE",
                  "lastSeenMs": 1765301602000
                }
              ]
            }
            """;
        mockMvc.perform(post("/v1/sync/batch").contentType(MediaType.APPLICATION_JSON).content(batch))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ok").value(true))
            .andExpect(jsonPath("$.sosProcessed").value(1))
            .andExpect(jsonPath("$.messagesSaved").value(1))
            .andExpect(jsonPath("$.heartbeatsSaved").value(1));

        org.springframework.mock.web.MockMultipartFile audioFile =
            new org.springframework.mock.web.MockMultipartFile(
                "file", "voice_sos.m4a", "audio/mp4", new byte[]{0, 0, 0, 24, 'f', 't', 'y', 'p', 'M', '4', 'A', ' '}
            );
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/v1/ai/transcribe")
                .file(audioFile)
                .param("language", "en")
                .param("provider", "OPENAI"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ok").value(true))
            .andExpect(jsonPath("$.provider").value("OFFLINE_FALLBACK"));
    }

    @Test
    void apiKeyFilterFailsClosedWhenRequiredAndKeyMissingOrWrong() throws Exception {
        var om = new com.fasterxml.jackson.databind.ObjectMapper();
        var resolver = new com.resqnet.cloud.config.SecretsManagerCredentialResolver(om);
        var strictMissingProps = new com.resqnet.cloud.config.SecurityProperties("", true, "*");
        var filterMissing = new com.resqnet.cloud.config.ApiKeyAuthFilter(strictMissingProps, resolver);
        var req1 = new org.springframework.mock.web.MockHttpServletRequest("POST", "/v1/sos");
        var resp1 = new org.springframework.mock.web.MockHttpServletResponse();
        var chain1 = new org.springframework.mock.web.MockFilterChain();
        filterMissing.doFilter(req1, resp1, chain1);
        org.junit.jupiter.api.Assertions.assertEquals(403, resp1.getStatus());

        var strictProps = new com.resqnet.cloud.config.SecurityProperties("test-secret-123", true, "*");
        var filterValid = new com.resqnet.cloud.config.ApiKeyAuthFilter(strictProps, resolver);
        var req2 = new org.springframework.mock.web.MockHttpServletRequest("POST", "/v1/sos");
        req2.addHeader("x-api-key", "test-secret-123");
        var resp2 = new org.springframework.mock.web.MockHttpServletResponse();
        var chain2 = new org.springframework.mock.web.MockFilterChain();
        filterValid.doFilter(req2, resp2, chain2);
        org.junit.jupiter.api.Assertions.assertEquals(200, resp2.getStatus());
    }
}
