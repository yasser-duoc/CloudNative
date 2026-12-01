package com.digitalfix.workorders.repository;

import com.digitalfix.workorders.domain.WorkOrder;
import com.digitalfix.workorders.domain.WorkOrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.time.Instant;

public interface WorkOrderRepository extends JpaRepository<WorkOrder, Long> {

    List<WorkOrder> findByStatus(WorkOrderStatus status);

    List<WorkOrder> findByCreatedAtBetween(Instant from, Instant to);

    List<WorkOrder> findByStatusAndCreatedAtBetween(WorkOrderStatus status, Instant from, Instant to);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select wo from WorkOrder wo where wo.id = :id")
    java.util.Optional<WorkOrder> findByIdForUpdate(@Param("id") Long id);
}
