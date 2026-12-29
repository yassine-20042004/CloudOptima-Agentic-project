package com.cloudoptima.agent.policy.impl;

import com.cloudoptima.agent.model.AgentDecisionSession;
import com.cloudoptima.agent.model.ExecutionMode;
import com.cloudoptima.agent.model.FinOpsPolicy;
import com.cloudoptima.agent.policy.PolicyEvaluator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.Yaml;

import java.util.List;
import java.util.Map;

@Component
public class YamlPolicyEvaluatorImpl implements PolicyEvaluator {

    private static final Logger log = LoggerFactory.getLogger(YamlPolicyEvaluatorImpl.class);

    @Override
    public boolean isProposalAllowed(AgentDecisionSession session, List<FinOpsPolicy> policies) {
        if (policies == null || policies.isEmpty()) {
            return true;
        }
        Yaml yaml = new Yaml();

        for (FinOpsPolicy policy : policies) {
            if (!Boolean.TRUE.equals(policy.getActive()) || !matchesScope(policy, session)) {
                continue;
            }
            if (policy.getMaxBlastRadius() != null && session.getBlastRadiusScore() != null
                    && session.getBlastRadiusScore() > policy.getMaxBlastRadius()) {
                return false;
            }
            Map<?, ?> yamlMap = safeLoadYamlMap(yaml, policy.getYamlRule(), policy.getPolicyName());
            if (yamlMap != null) {
                Object maxBlastYaml = yamlMap.get("maxBlastRadius");
                if (maxBlastYaml instanceof Number n && session.getBlastRadiusScore() != null
                        && session.getBlastRadiusScore() > n.doubleValue()) {
                    return false;
                }
                if (Boolean.FALSE.equals(yamlMap.get("allowDestructive")) && isDestructive(session.getProposedAction())) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public boolean requiresHumanApproval(AgentDecisionSession session, List<FinOpsPolicy> policies) {
        if (session.getExecutionMode() == ExecutionMode.SUPERVISED) {
            return true;
        }
        if (session.getExecutionMode() == ExecutionMode.SIMULATION) {
            return false;
        }
        if (policies == null || policies.isEmpty()) {
            return false;
        }
        Yaml yaml = new Yaml();
        for (FinOpsPolicy policy : policies) {
            if (!Boolean.TRUE.equals(policy.getActive()) || !matchesScope(policy, session)) {
                continue;
            }
            if (Boolean.TRUE.equals(policy.getRequireHumanApproval())) {
                return true;
            }
            Map<?, ?> yamlMap = safeLoadYamlMap(yaml, policy.getYamlRule(), policy.getPolicyName());
            if (yamlMap != null && Boolean.TRUE.equals(yamlMap.get("requireHumanApproval"))) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesScope(FinOpsPolicy policy, AgentDecisionSession session) {
        boolean envMatches = policy.getScopeEnvironment() == null
                || policy.getScopeEnvironment().isBlank()
                || "*".equals(policy.getScopeEnvironment())
                || policy.getScopeEnvironment().equalsIgnoreCase(session.getEnvironment());
        boolean teamMatches = policy.getScopeTeam() == null
                || policy.getScopeTeam().isBlank()
                || "*".equals(policy.getScopeTeam())
                || policy.getScopeTeam().equalsIgnoreCase(session.getTeam());
        return envMatches && teamMatches;
    }

    private boolean isDestructive(String action) {
        if (action == null) return false;
        String upper = action.toUpperCase();
        return upper.contains("TERMINATE") || upper.contains("DELETE") || upper.contains("DESTROY");
    }

    private Map<?, ?> safeLoadYamlMap(Yaml yaml, String yamlRule, String policyName) {
        if (yamlRule == null || yamlRule.isBlank()) {
            return null;
        }
        try {
            Object parsed = yaml.load(yamlRule);
            return parsed instanceof Map<?, ?> map ? map : null;
        } catch (Exception ex) {
            log.warn("Invalid YAML syntax in policy [{}]: {}", policyName, ex.getMessage());
            return null;
        }
    }
}
