package com.digitalfix.workorders.service;

import com.digitalfix.workorders.domain.WorkOrder;
import com.digitalfix.workorders.domain.WorkOrderStatus;
import com.digitalfix.workorders.domain.dto.WorkOrderRequest;
import com.digitalfix.workorders.domain.dto.WorkOrderResponse;
import com.digitalfix.workorders.event.WorkOrderEvent;
import com.digitalfix.workorders.publisher.WorkOrderEventPublisher;
import com.digitalfix.workorders.repository.WorkOrderRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

@ExtendWith(MockitoExtension.class)
class WorkOrderServiceTest {

    @Mock
    private WorkOrderRepository repository;

    @Mock
    private WorkOrderEventPublisher eventPublisher;

    @Mock
    private CatalogStockClient catalogStockClient;

    @InjectMocks
    private WorkOrderService service;

    @Test
    void createPersistsWorkOrder() {
        WorkOrderRequest request = new WorkOrderRequest();
        request.setCustomerName("Cliente Test");
        request.setCustomerEmail("cliente@test.cl");
        request.setServiceId(1L);
        request.setDescription("Mantención preventiva");

        WorkOrder saved = new WorkOrder();
        saved.setId(10L);
        saved.setCustomerName("Cliente Test");
        saved.setServiceId(1L);
        saved.setDescription("Mantención preventiva");
        saved.setStatus(WorkOrderStatus.CREADA);

        when(repository.save(any(WorkOrder.class))).thenReturn(saved);

        WorkOrderResponse response = service.create(request, "tester@digitalfix.cl");

        assertThat(response.getId()).isEqualTo(10L);
        assertThat(response.getStatus()).isEqualTo(WorkOrderStatus.CREADA);
        verify(repository).save(any(WorkOrder.class));
        verify(eventPublisher).publish(any(WorkOrderEvent.class));
    }

    @Test
    void rejectsSkippingTravelStateWhenStartingExecution() {
        WorkOrder assigned = new WorkOrder();
        assigned.setId(11L);
        assigned.setStatus(WorkOrderStatus.ASIGNADA);
        assigned.setAssignedTo("technician");
        when(repository.findByIdForUpdate(11L)).thenReturn(Optional.of(assigned));

        assertThatThrownBy(() -> service.updateStatus(
                11L, WorkOrderStatus.EN_EJECUCIÓN, "technician", "token"))
                .isInstanceOf(ResponseStatusException.class);

        verify(repository, org.mockito.Mockito.never()).save(any(WorkOrder.class));
        verify(eventPublisher, org.mockito.Mockito.never()).publish(any(WorkOrderEvent.class));
    }

    @Test
    void consumesSelectedSparePartWhenAssigningOrder() {
        WorkOrder order = new WorkOrder();
        order.setId(12L);
        order.setStatus(WorkOrderStatus.CREADA);
        order.setSparePartId(3L);
        order.setSparePartQuantity(2);
        when(repository.findByIdForUpdate(12L)).thenReturn(Optional.of(order));
        when(repository.save(any(WorkOrder.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.updateStatus(12L, WorkOrderStatus.ASIGNADA, "technician", "token");

        verify(catalogStockClient).consume(3L, 2, "token");
        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.ASIGNADA);
    }

    @Test
    void leavesOrderUnassignedWhenStockIsInsufficient() {
        WorkOrder order = new WorkOrder();
        order.setId(13L);
        order.setStatus(WorkOrderStatus.CREADA);
        order.setSparePartId(3L);
        order.setSparePartQuantity(2);
        when(repository.findByIdForUpdate(13L)).thenReturn(Optional.of(order));
        doThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient stock"))
                .when(catalogStockClient).consume(3L, 2, "token");

        assertThatThrownBy(() -> service.updateStatus(
                13L, WorkOrderStatus.ASIGNADA, "technician", "token"))
                .isInstanceOf(ResponseStatusException.class);

        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.CREADA);
        verify(repository, org.mockito.Mockito.never()).save(any(WorkOrder.class));
    }
}
