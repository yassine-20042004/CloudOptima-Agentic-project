package com.cloudoptima.cost.service;

import com.cloudoptima.cost.api.ApiDtos.AllocationRuleResponse;
import com.cloudoptima.cost.api.ApiDtos.CreateAllocationRuleRequest;
import com.cloudoptima.cost.domain.AllocationRuleEntity;
import com.cloudoptima.cost.domain.AllocationStrategy;
import com.cloudoptima.cost.model.SplitShare;
import com.cloudoptima.cost.repository.AllocationRuleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/**
 * Manages configurable tagging and cost imputation rules.
 */
@Service
public class AllocationRuleService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100.00");

    private final AllocationRuleRepository ruleRepository;
    private final JsonHelper jsonHelper;

    public AllocationRuleService(AllocationRuleRepository ruleRepository, JsonHelper jsonHelper) {
        this.ruleRepository = ruleRepository;
        this.jsonHelper = jsonHelper;
    }

    @Transactional
    public AllocationRuleResponse create(CreateAllocationRuleRequest request) {
        String trimmedName = request.name().trim();
        if (ruleRepository.existsByNameIgnoreCase(trimmedName)) {
            throw new DuplicateResourceException("Allocation rule already exists with name: " + trimmedName);
        }

        validateRulePayload(request);

        AllocationRuleEntity entity = new AllocationRuleEntity();
        entity.setName(trimmedName);
        entity.setPriority(request.priority() != null ? request.priority() : 100);
        entity.setStrategy(request.strategy());
        entity.setMatchProvider(request.matchProvider());
        entity.setMatchResourceType(trimOrNull(request.matchResourceType()));
        entity.setMatchResourcePrefix(trimOrNull(request.matchResourcePrefix()));
        entity.setMatchTagKey(lowerOrNull(request.matchTagKey()));
        entity.setMatchTagValue(lowerOrNull(request.matchTagValue()));
        entity.setTargetTeam(lowerOrNull(request.targetTeam()));
        entity.setTargetProduct(lowerOrNull(request.targetProduct()));
        entity.setTargetEnvironment(lowerOrNull(request.targetEnvironment()));
        entity.setCostCenterCode(upperOrNull(request.costCenterCode()));
        entity.setSplitAllocationsJson(request.splitAllocations() != null
                ? jsonHelper.writeJson(request.splitAllocations())
                : null);
        entity.setActive(true);

        return toResponse(ruleRepository.save(entity));
    }

    @Transactional(readOnly = true)
    public List<AllocationRuleResponse> listAll() {
        return ruleRepository.findAllByOrderByPriorityAscIdAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AllocationRuleResponse setActive(Long ruleId, boolean active) {
        AllocationRuleEntity entity = ruleRepository.findById(ruleId)
                .orElseThrow(() -> new ResourceNotFoundException("Allocation rule not found: " + ruleId));
        entity.setActive(active);
        return toResponse(ruleRepository.save(entity));
    }

    private void validateRulePayload(CreateAllocationRuleRequest request) {
        if (request.strategy() == AllocationStrategy.SHARED_SPLIT) {
            List<SplitShare> shares = request.splitAllocations();
            if (shares == null || shares.isEmpty()) {
                throw new IllegalArgumentException("SHARED_SPLIT rule requires non-empty splitAllocations");
            }
            BigDecimal sum = shares.stream()
                    .map(SplitShare::percentage)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (sum.compareTo(ONE_HUNDRED) != 0) {
                throw new IllegalArgumentException(
                        "SHARED_SPLIT percentages must sum to 100.00, got: " + sum
                );
            }
        } else {
            if (isBlank(request.targetTeam()) && isBlank(request.costCenterCode())) {
                throw new IllegalArgumentException(
                        request.strategy() + " rule requires targetTeam or costCenterCode"
                );
            }
        }

        if (request.strategy() == AllocationStrategy.TAG_MATCH
                && (isBlank(request.matchTagKey()) || isBlank(request.matchTagValue()))) {
            throw new IllegalArgumentException("TAG_MATCH rule requires matchTagKey and matchTagValue");
        }
    }

    private AllocationRuleResponse toResponse(AllocationRuleEntity entity) {
        return new AllocationRuleResponse(
                entity.getId(),
                entity.getName(),
                entity.getPriority(),
                entity.getStrategy(),
                entity.getMatchProvider(),
                entity.getMatchResourceType(),
                entity.getMatchResourcePrefix(),
                entity.getMatchTagKey(),
                entity.getMatchTagValue(),
                entity.getTargetTeam(),
                entity.getTargetProduct(),
                entity.getTargetEnvironment(),
                entity.getCostCenterCode(),
                jsonHelper.readSplitShares(entity.getSplitAllocationsJson()),
                entity.isActive(),
                entity.getCreatedAt()
        );
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String trimOrNull(String s) {
        return isBlank(s) ? null : s.trim();
    }

    private static String lowerOrNull(String s) {
        return isBlank(s) ? null : s.trim().toLowerCase(Locale.ROOT);
    }

    private static String upperOrNull(String s) {
        return isBlank(s) ? null : s.trim().toUpperCase(Locale.ROOT);
    }
}
