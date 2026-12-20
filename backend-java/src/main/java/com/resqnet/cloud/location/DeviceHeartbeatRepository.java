package com.resqnet.cloud.location;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DeviceHeartbeatRepository extends JpaRepository<DeviceHeartbeatEntity, String> {
    List<DeviceHeartbeatEntity> findByReachabilityStatus(String status);
}
