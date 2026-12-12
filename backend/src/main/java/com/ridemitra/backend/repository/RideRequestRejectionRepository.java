package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.RideRequestRejection;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * Repository tracking driver rejections of open {@code RideRequest} dispatches.
 */
public interface RideRequestRejectionRepository extends BaseRepository<RideRequestRejection, Long> {

    boolean existsByRideRequestIdAndDriverProfileId(Long rideRequestId, Long driverProfileId);

    @Query("SELECT r.rideRequest.id FROM RideRequestRejection r WHERE r.driverProfile.id = :driverProfileId")
    List<Long> findRejectedRequestIdsByDriverProfileId(@Param("driverProfileId") Long driverProfileId);
}
