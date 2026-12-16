package com.cloudoptima.agent.policy.impl;

import com.cloudoptima.agent.model.AgentDecisionSession;
import com.cloudoptima.agent.model.FinOpsPolicy;
import com.cloudoptima.agent.policy.PolicyEvaluator;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.Yaml;

import java.util.List;
import java.util.Map;

@Component
public class YamlPolicyEvaluatorImpl implements PolicyEvaluator {

    @Override
    public boolean isProposalAllowed(AgentDecisionSession session, List<FinOpsPolicy> policies) {
        if (policies == null || policies.isEmpty()) {
            return true;
        }
        Yaml yaml = new Yaml();

        for (FinOpsPolicy policy : policies) {
            if (!Boolean.TRUE.equals(policy.getActive())) {
                continue;
            }
            boolean envMatches = policy.getScopeEnvironment() == null
                    || policy.getScopeEnvironment().isBlank()
                    || policy.getScopeEnvironment().equalsIgnoreCase(session.getEnvironment());
            boolean teamMatches = policy.getScopeTeam() == null
                    || policy.getScopeTeam().isBlank()
                    || policy.getScopeTeam().equalsIgnoreCase(session.getTeam());

            if (envMatches && teamMatches) {
                if (policy.getMaxBlastRadius() != null && session.getBlastRadiusScore() != null
                        && session.getBlastRadiusScore() > policy.getMaxBlastRadius()) {
                    return false;
                }
                if (policy.getYamlRule() != null && !policy.getYamlRule().isBlank()) {
                    Object parsed = yaml.load(policy.getYamlRule());
                    if (parsed instanceof Map<?, ?> map && Boolean.FALSE.equals(map.get("allowDestructive"))) {
                        if (session.getProposedAction() != null
                                && session.getProposedAction().toUpperCase().contains("TERMINATE")) {
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }
}
