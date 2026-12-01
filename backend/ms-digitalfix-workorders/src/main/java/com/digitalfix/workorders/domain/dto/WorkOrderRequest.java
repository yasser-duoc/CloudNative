package com.digitalfix.workorders.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Positive;

public class WorkOrderRequest {

    @NotBlank(message = "customerName es obligatorio")
    @Size(max = 120)
    private String customerName;

    @NotBlank(message = "customerEmail es obligatorio")
    @Email
    @Size(max = 254)
    private String customerEmail;

    @NotNull(message = "serviceId es obligatorio")
    private Long serviceId;

    @Positive(message = "sparePartId debe ser positivo")
    private Long sparePartId;

    @Positive(message = "sparePartQuantity debe ser mayor que cero")
    private Integer sparePartQuantity;

    @Size(max = 2000)
    private String description;

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public void setCustomerEmail(String customerEmail) {
        this.customerEmail = customerEmail;
    }

    public Long getServiceId() {
        return serviceId;
    }

    public void setServiceId(Long serviceId) {
        this.serviceId = serviceId;
    }

    public Long getSparePartId() {
        return sparePartId;
    }

    public void setSparePartId(Long sparePartId) {
        this.sparePartId = sparePartId;
    }

    public Integer getSparePartQuantity() {
        return sparePartQuantity;
    }

    public void setSparePartQuantity(Integer sparePartQuantity) {
        this.sparePartQuantity = sparePartQuantity;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

}
