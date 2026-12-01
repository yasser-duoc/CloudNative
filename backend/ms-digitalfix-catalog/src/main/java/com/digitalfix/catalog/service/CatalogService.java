package com.digitalfix.catalog.service;

import com.digitalfix.catalog.domain.ServiceItem;
import com.digitalfix.catalog.domain.SparePart;
import com.digitalfix.catalog.repository.ServiceItemRepository;
import com.digitalfix.catalog.repository.SparePartRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@Transactional
public class CatalogService {

    private final ServiceItemRepository serviceItemRepository;
    private final SparePartRepository sparePartRepository;

    public CatalogService(ServiceItemRepository serviceItemRepository,
                          SparePartRepository sparePartRepository) {
        this.serviceItemRepository = serviceItemRepository;
        this.sparePartRepository = sparePartRepository;
    }

    @Transactional(readOnly = true)
    public List<ServiceItem> listServices() {
        return serviceItemRepository.findByActiveTrue();
    }

    public ServiceItem createService(ServiceItem service) {
        return serviceItemRepository.save(service);
    }

    public ServiceItem updateService(Long id, ServiceItem input) {
        ServiceItem current = serviceItemRepository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Service not found: " + id));
        current.setName(input.getName()); current.setCategory(input.getCategory());
        current.setUnitPrice(input.getUnitPrice()); current.setDescription(input.getDescription());
        current.setActive(input.isActive());
        return serviceItemRepository.save(current);
    }

    public void deactivateService(Long id) {
        ServiceItem current = serviceItemRepository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Service not found: " + id));
        current.setActive(false); serviceItemRepository.save(current);
    }

    @Transactional(readOnly = true)
    public List<SparePart> listSpareParts() {
        return sparePartRepository.findByActiveTrue();
    }

    public SparePart createSparePart(SparePart sparePart) {
        validateStock(sparePart.getStock());
        return sparePartRepository.save(sparePart);
    }

    public SparePart updateSparePart(Long id, SparePart input) {
        validateStock(input.getStock());
        SparePart current = sparePartRepository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Spare part not found: " + id));
        current.setName(input.getName()); current.setSku(input.getSku()); current.setStock(input.getStock());
        current.setUnitPrice(input.getUnitPrice()); current.setActive(input.isActive());
        return sparePartRepository.save(current);
    }

    private void validateStock(Integer stock) {
        if (stock == null || stock < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock must be zero or greater");
        }
    }

    public void deactivateSparePart(Long id) {
        SparePart current = sparePartRepository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Spare part not found: " + id));
        current.setActive(false); sparePartRepository.save(current);
    }

    public SparePart updateSparePartStock(Long id, Integer stock) {
        if (stock == null || stock < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock cannot be negative");
        }
        SparePart sparePart = sparePartRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Spare part not found: " + id));
        sparePart.setStock(stock);
        return sparePartRepository.save(sparePart);
    }

    public void consumeSparePartStock(Long id, Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity must be greater than zero");
        }
        if (sparePartRepository.consumeStock(id, quantity) == 1) {
            return;
        }
        SparePart part = sparePartRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Spare part not found: " + id));
        if (!part.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Spare part is inactive: " + id);
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient stock for spare part: " + id);
    }
}
