package com.cloudoptima.cost.service;

import com.cloudoptima.cost.api.ApiDtos.CostCenterResponse;
import com.cloudoptima.cost.api.ApiDtos.CreateCostCenterRequest;
import com.cloudoptima.cost.domain.CostCenterEntity;
import com.cloudoptima.cost.repository.CostCenterRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/**
 * Manages business unit cost centers and their monthly budgets.
 */
@Service
public class CostCenterService {

    private final CostCenterRepository costCenterRepository;

    public CostCenterService(CostCenterRepository costCenterRepository) {
        this.costCenterRepository = costCenterRepository;
    }

    @Transactional
    public CostCenterResponse create(CreateCostCenterRequest request) {
        String normalizedCode = request.code().trim().toUpperCase(Locale.ROOT);
        if (costCenterRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new DuplicateResourceException("Cost center already exists with code: " + normalizedCode);
        }

        CostCenterEntity entity = new CostCenterEntity();
        entity.setCode(normalizedCode);
        entity.setName(request.name().trim());
        entity.setDepartment(request.department().trim());
        entity.setOwner(request.owner() != null ? request.owner().trim() : null);
        entity.setMonthlyBudget(request.monthlyBudget());
        entity.setCurrency(request.currency() != null && !request.currency().isBlank()
                ? request.currency().trim().toUpperCase(Locale.ROOT)
                : "USD");

        return toResponse(costCenterRepository.save(entity));
    }

    @Transactional(readOnly = true)
    public List<CostCenterResponse> listAll() {
        return costCenterRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CostCenterResponse getByCode(String code) {
        CostCenterEntity entity = costCenterRepository.findByCodeIgnoreCase(code.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Cost center not found: " + code));
        return toResponse(entity);
    }

    private CostCenterResponse toResponse(CostCenterEntity entity) {
        return new CostCenterResponse(
                entity.getId(),
                entity.getCode(),
                entity.getName(),
                entity.getDepartment(),
                entity.getOwner(),
                entity.getMonthlyBudget(),
                entity.getCurrency(),
                entity.getCreatedAt()
        );
    }
}
