package com.cloudoptima.cost.engine;

import com.cloudoptima.cost.dto.NormalizedCostEvent;
import com.cloudoptima.cost.model.CostAllocationRecord;
import com.cloudoptima.cost.model.TaggingRule;

import java.util.List;

/**
 * Interface du moteur d'allocation intelligente et d'imputation des coûts aux unités métier.
 */
public interface AllocationEngine {

    CostAllocationRecord allocateCost(NormalizedCostEvent event, List<TaggingRule> activeRules);

    double computeWasteScore(NormalizedCostEvent event);
}
