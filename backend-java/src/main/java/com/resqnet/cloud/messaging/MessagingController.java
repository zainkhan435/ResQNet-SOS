package com.resqnet.cloud.messaging;

import com.resqnet.cloud.users.UserProfileEntity;
import com.resqnet.cloud.users.UserProfileRepository;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/v1")
public class MessagingController {
    private final SyncedMessageRepository messageRepo;
    private final UserProfileRepository profileRepo;

    public MessagingController(SyncedMessageRepository messageRepo, UserProfileRepository profileRepo) {
        this.messageRepo = messageRepo;
        this.profileRepo = profileRepo;
    }

    @PostMapping("/chat/messages")
    public Map<String, Object> syncMessage(@RequestBody SyncedMessageEntity msg) {
        if (msg.getMessageId() == null || msg.getMessageId().isBlank() || msg.getSenderDeviceId() == null || msg.getSenderDeviceId().isBlank()) {
            throw new IllegalArgumentException("messageId and senderDeviceId are required");
        }
        if (messageRepo.existsById(msg.getMessageId())) {
            return Map.of("ok", true, "status", "DUPLICATE_IGNORED", "messageId", msg.getMessageId());
        }
        if (msg.getSentAtMs() <= 0) msg.setSentAtMs(System.currentTimeMillis());
        SyncedMessageEntity saved = messageRepo.save(msg);
        return Map.of("ok", true, "status", "SAVED", "message", saved);
    }

    @GetMapping("/chat/messages")
    public Map<String, Object> getConversation(
        @RequestParam(required = false) String conversationId,
        @RequestParam(required = false) String groupId
    ) {
        var items = groupId != null && !groupId.isBlank()
            ? messageRepo.findByGroupIdOrderBySentAtMsAsc(groupId)
            : (conversationId != null && !conversationId.isBlank()
                ? messageRepo.findByConversationIdOrderBySentAtMsAsc(conversationId)
                : messageRepo.findByChannelTypeOrderBySentAtMsDesc("DIRECT"));
        return Map.of("ok", true, "count", items.size(), "items", items);
    }

    public record CheckInRequest(
        String id,
        String deviceId,
        String displayName,
        String note,
        Double lat,
        Double lng,
        Long ts
    ) {}

    @PostMapping("/checkin")
    public Map<String, Object> recordSafeCheckIn(@RequestBody CheckInRequest req) {
        if (req.deviceId() == null || req.deviceId().isBlank()) {
            throw new IllegalArgumentException("deviceId is required");
        }
        long ts = req.ts() != null && req.ts() > 0 ? req.ts() : System.currentTimeMillis();
        String msgId = req.id() != null && !req.id().isBlank() ? req.id() : "safe-" + req.deviceId() + "-" + ts;

        if (!messageRepo.existsById(msgId)) {
            SyncedMessageEntity entity = new SyncedMessageEntity();
            entity.setMessageId(msgId);
            entity.setChannelType("CHECKIN");
            entity.setConversationId("safety-checkin");
            entity.setSenderDeviceId(req.deviceId());
            entity.setSenderName(req.displayName());
            entity.setContentType("SAFE_CHECKIN");
            entity.setBodyText(req.note() != null && !req.note().isBlank() ? req.note() : "I AM SAFE");
            entity.setLat(req.lat());
            entity.setLng(req.lng());
            entity.setSentAtMs(ts);
            messageRepo.save(entity);
        }

        UserProfileEntity profile = profileRepo.findById(req.deviceId()).orElseGet(() -> {
            UserProfileEntity p = new UserProfileEntity();
            p.setDeviceId(req.deviceId());
            p.setRole("CITIZEN");
            return p;
        });
        if (req.displayName() != null) profile.setDisplayName(req.displayName());
        profile.setSafetyStatus("SAFE");
        profile.setLastUpdatedMs(ts);
        profileRepo.save(profile);

        return Map.of("ok", true, "status", "SAFE_CHECKIN_RECORDED", "deviceId", req.deviceId(), "ts", ts);
    }

    @GetMapping("/checkin")
    public Map<String, Object> listCheckIns() {
        var list = messageRepo.findByChannelTypeOrderBySentAtMsDesc("CHECKIN");
        return Map.of("ok", true, "count", list.size(), "items", list);
    }
}
