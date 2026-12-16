package com.cloudoptima.cost.service;

import com.cloudoptima.cost.dto.*;
import com.cloudoptima.cost.model.CostAllocationRecord;
import com.cloudoptima.cost.model.TaggingRule;
import com.cloudoptima.cost.model.TeamBudget;

import java.util.List;

/**
 * Interface principale du service d'allocation des coûts, règles de tagging et budgets.
 */
public interface CostAllocationService {

    CostAllocationRecord processCostEvent(NormalizedCostEvent event);

    List<CostAllocationRecord> getAllAllocations();

    List<TeamCostBreakdownResponse> getTeamBreakdowns();

    TaggingRule createTaggingRule(TaggingRuleRequest request);

    List<TaggingRule> getAllTaggingRules();

    TeamBudget upsertTeamBudget(TeamBudgetRequest request);

    List<TeamBudget> getAllBudgets();

    void triggerAsyncRecalculation(String team, String reason);

    void recalculateTeamAllocations(String team);
}
