package com.familyhome.vehicle;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VehicleBookingRepository extends JpaRepository<VehicleBooking, Long> {
    void deleteByVehicleId(Long vehicleId);

    List<VehicleBooking> findByDateBetweenOrderByDateAsc(LocalDate start, LocalDate end);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM VehicleBooking b WHERE b.user.id = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
