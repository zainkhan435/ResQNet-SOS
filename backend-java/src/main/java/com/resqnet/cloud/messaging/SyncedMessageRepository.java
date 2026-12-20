package com.resqnet.cloud.messaging;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SyncedMessageRepository extends JpaRepository<SyncedMessageEntity, String> {
    List<SyncedMessageEntity> findByConversationIdOrderBySentAtMsAsc(String conversationId);
    List<SyncedMessageEntity> findByGroupIdOrderBySentAtMsAsc(String groupId);
    List<SyncedMessageEntity> findByChannelTypeOrderBySentAtMsDesc(String channelType);
}
