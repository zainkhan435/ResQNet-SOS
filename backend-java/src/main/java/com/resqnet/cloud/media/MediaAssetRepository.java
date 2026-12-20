package com.resqnet.cloud.media;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MediaAssetRepository extends JpaRepository<MediaAssetEntity, String> {
    List<MediaAssetEntity> findBySosIdOrderByCreatedAtMsDesc(String sosId);
}
