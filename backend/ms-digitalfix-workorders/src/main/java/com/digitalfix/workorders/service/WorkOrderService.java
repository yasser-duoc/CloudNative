package com.digitalfix.workorders.service;

import com.digitalfix.workorders.domain.WorkOrder;
import com.digitalfix.workorders.domain.WorkOrderStatus;
import com.digitalfix.workorders.domain.dto.WorkOrderRequest;
import com.digitalfix.workorders.domain.dto.WorkOrderResponse;
import com.digitalfix.workorders.event.WorkOrderEvent;
import com.digitalfix.workorders.publisher.WorkOrderEventPublisher;
import com.digitalfix.workorders.repository.WorkOrderRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;
import java.time.Instant;

@Service
@Transactional
public class WorkOrderService {

    private final WorkOrderRepository repository;
    private final WorkOrderEventPublisher eventPublisher;
    private final CatalogStockClient catalogStockClient;

    public WorkOrderService(WorkOrderRepository repository, WorkOrderEventPublisher eventPublisher,
                            CatalogStockClient catalogStockClient) {
        this.repository = repository;
        this.eventPublisher = eventPublisher;
        this.catalogStockClient = catalogStockClient;
    }

    public WorkOrderResponse create(WorkOrderRequest request, String createdBy) {
        WorkOrder order = new WorkOrder();
        order.setCustomerName(request.getCustomerName());
        order.setCustomerEmail(request.getCustomerEmail());
        order.setServiceId(request.getServiceId());
        if ((request.getSparePartId() == null) != (request.getSparePartQuantity() == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "sparePartId and sparePartQuantity must be provided together");
        }
        order.setSparePartId(request.getSparePartId());
        order.setSparePartQuantity(request.getSparePartQuantity());
        order.setDescription(request.getDescription());
        order.setStatus(WorkOrderStatus.CREADA);
        order.setCreatedBy(createdBy);

        WorkOrder saved = repository.save(order);
        publishEvent(WorkOrderEvent.TYPE_CREATED, saved, createdBy);

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<WorkOrderResponse> findAll() {
        return repository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<WorkOrderResponse> findAll(WorkOrderStatus status, Instant from, Instant to) {
        WorkOrderStatus normalizedStatus = normalizeStatus(status);
        List<WorkOrder> orders = normalizedStatus == null ? repository.findAll() : repository.findByStatus(normalizedStatus);
        return orders.stream()
                .filter(order -> from == null || !order.getCreatedAt().isBefore(from))
                .filter(order -> to == null || !order.getCreatedAt().isAfter(to))
                .map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public WorkOrderResponse findById(Long id) {
        return toResponse(findEntity(id));
    }

    public WorkOrderResponse updateStatus(Long id, WorkOrderStatus status, String actor, String accessToken) {
        WorkOrder order = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Work order not found: " + id));
        WorkOrderStatus currentStatus = normalizeStatus(order.getStatus());
        WorkOrderStatus nextStatus = normalizeStatus(status);
        if (nextStatus == null || currentStatus == nextStatus || !isTransitionAllowed(currentStatus, nextStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid work order status transition");
        }
        if (nextStatus == WorkOrderStatus.EN_EJECUCIÓN
                && (order.getAssignedTo() == null || order.getAssignedTo().isBlank())) {
            if (actor == null || actor.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "A work order must be assigned before execution");
            }
            order.setAssignedTo(actor);
        }
        if (nextStatus == WorkOrderStatus.ASIGNADA && (order.getAssignedTo() == null || order.getAssignedTo().isBlank())) {
            if (actor == null || actor.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "A work order must be assigned to a technician");
            }
            order.setAssignedTo(actor);
        }
        if (nextStatus == WorkOrderStatus.ASIGNADA && order.getSparePartId() != null) {
            catalogStockClient.consume(order.getSparePartId(), order.getSparePartQuantity(), accessToken);
        }
        order.setStatus(nextStatus);
        order.setUpdatedAt(Instant.now());
        WorkOrder saved = repository.save(order);
        publishEvent(nextStatus == WorkOrderStatus.CERRADA
                ? WorkOrderEvent.TYPE_COMPLETED
                : WorkOrderEvent.TYPE_STATUS_CHANGED, saved, actor);

        return toResponse(saved);
    }

    private void publishEvent(String eventType, WorkOrder order, String actor) {
        eventPublisher.publish(new WorkOrderEvent(
                UUID.randomUUID().toString(),
                eventType,
                order.getId(),
                order.getStatus() == null ? null : order.getStatus().name(),
                order.getCustomerName(),
                order.getCustomerEmail(),
                actor,
                Instant.now()));
    }

    private boolean isTransitionAllowed(WorkOrderStatus current, WorkOrderStatus next) {
        if (current == next) return true;
        return switch (current) {
            case CREADA -> next == WorkOrderStatus.ASIGNADA || next == WorkOrderStatus.CANCELADA;
            case ASIGNADA -> next == WorkOrderStatus.EN_DESPLAZAMIENTO
                    || next == WorkOrderStatus.CANCELADA;
            case EN_DESPLAZAMIENTO -> next == WorkOrderStatus.EN_EJECUCIÓN
                    || next == WorkOrderStatus.CANCELADA;
            case EN_EJECUCIÓN -> next == WorkOrderStatus.CERRADA || next == WorkOrderStatus.CANCELADA;
            case CERRADA, CANCELADA, PENDING -> false;
        };
    }

    private WorkOrderStatus normalizeStatus(WorkOrderStatus status) {
        return status == WorkOrderStatus.PENDING ? WorkOrderStatus.CREADA : status;
    }

    private WorkOrder findEntity(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Work order not found: " + id));
    }

    private WorkOrderResponse toResponse(WorkOrder order) {
        WorkOrderResponse response = new WorkOrderResponse();
        response.setId(order.getId());
        response.setCustomerName(order.getCustomerName());
        response.setCustomerEmail(order.getCustomerEmail());
        response.setServiceId(order.getServiceId());
        response.setSparePartId(order.getSparePartId());
        response.setSparePartQuantity(order.getSparePartQuantity());
        response.setDescription(order.getDescription());
        response.setStatus(normalizeStatus(order.getStatus()));
        response.setAssignedTo(order.getAssignedTo());
        response.setCreatedBy(order.getCreatedBy());
        response.setCreatedAt(order.getCreatedAt());
        return response;
    }
}
