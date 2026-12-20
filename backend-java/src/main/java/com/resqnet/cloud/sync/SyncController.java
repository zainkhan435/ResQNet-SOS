package com.resqnet.cloud.sync;

import com.resqnet.cloud.location.DeviceHeartbeatEntity;
import com.resqnet.cloud.location.DeviceHeartbeatRepository;
import com.resqnet.cloud.messaging.SyncedMessageEntity;
import com.resqnet.cloud.messaging.SyncedMessageRepository;
import com.resqnet.cloud.sos.ProtocolMessage;
import com.resqnet.cloud.sos.SosService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1/sync")
public class SyncController {
    private final SosService sosService;
    private final SyncedMessageRepository messageRepo;
    private final DeviceHeartbeatRepository heartbeatRepo;

    public SyncController(
        SosService sosService,
        SyncedMessageRepository messageRepo,
        DeviceHeartbeatRepository heartbeatRepo
    ) {
        this.sosService = sosService;
        this.messageRepo = messageRepo;
        this.heartbeatRepo = heartbeatRepo;
    }

    public record BatchSyncRequest(
        List<ProtocolMessage> sosAndAcks,
        List<SyncedMessageEntity> messages,
        List<DeviceHeartbeatEntity> heartbeats
    ) {}

    @PostMapping("/batch")
    public Map<String, Object> batchSync(@RequestBody BatchSyncRequest req, Authentication auth) {
        List<Map<String, Object>> sosResults = new ArrayList<>();
        if (req.sosAndAcks() != null) {
            for (ProtocolMessage pm : req.sosAndAcks()) {
                var res = sosService.processInbound(pm, auth);
                sosResults.add(res.body());
            }
        }
        int savedMessages = 0;
        if (req.messages() != null) {
            for (SyncedMessageEntity msg : req.messages()) {
                if (msg.getMessageId() != null && !msg.getMessageId().isBlank() && !messageRepo.existsById(msg.getMessageId())) {
                    if (msg.getSentAtMs() <= 0) msg.setSentAtMs(System.currentTimeMillis());
                    messageRepo.save(msg);
                    savedMessages++;
                }
            }
        }
        int savedHeartbeats = 0;
        if (req.heartbeats() != null) {
            for (DeviceHeartbeatEntity hb : req.heartbeats()) {
                if (hb.getDeviceId() != null && !hb.getDeviceId().isBlank()) {
                    if (hb.getLastSeenMs() <= 0) hb.setLastSeenMs(System.currentTimeMillis());
                    heartbeatRepo.save(hb);
                    savedHeartbeats++;
                }
            }
        }
        return Map.of(
            "ok", true,
            "sosProcessed", sosResults.size(),
            "messagesSaved", savedMessages,
            "heartbeatsSaved", savedHeartbeats,
            "sosResults", sosResults
        );
    }
}
