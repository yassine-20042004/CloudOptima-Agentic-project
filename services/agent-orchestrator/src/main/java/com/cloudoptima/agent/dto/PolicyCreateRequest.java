package com.cloudoptima.agent.dto;

import jakarta.validation.constraints.NotBlank;

public class PolicyCreateRequest {
    @NotBlank
    private String policyName;
    @NotBlank
    private String yamlRule;
    private String scopeTeam;
    private String scopeEnvironment;
    private Double maxBlastRadius;
    private Boolean requireHumanApproval;
    private Boolean autoSnapshotEnabled;

    public PolicyCreateRequest() {}

    public static Builder builder() { return new Builder(); }

    public String getPolicyName() { return policyName; }
    public void setPolicyName(String policyName) { this.policyName = policyName; }
    public String getYamlRule() { return yamlRule; }
    public void setYamlRule(String yamlRule) { this.yamlRule = yamlRule; }
    public String getScopeTeam() { return scopeTeam; }
    public void setScopeTeam(String scopeTeam) { this.scopeTeam = scopeTeam; }
    public String getScopeEnvironment() { return scopeEnvironment; }
    public void setScopeEnvironment(String scopeEnvironment) { this.scopeEnvironment = scopeEnvironment; }
    public Double getMaxBlastRadius() { return maxBlastRadius; }
    public void setMaxBlastRadius(Double maxBlastRadius) { this.maxBlastRadius = maxBlastRadius; }
    public Boolean getRequireHumanApproval() { return requireHumanApproval; }
    public void setRequireHumanApproval(Boolean requireHumanApproval) { this.requireHumanApproval = requireHumanApproval; }
    public Boolean getAutoSnapshotEnabled() { return autoSnapshotEnabled; }
    public void setAutoSnapshotEnabled(Boolean autoSnapshotEnabled) { this.autoSnapshotEnabled = autoSnapshotEnabled; }

    public static final class Builder {
        private final PolicyCreateRequest instance = new PolicyCreateRequest();

        public Builder policyName(String policyName) { instance.setPolicyName(policyName); return this; }
        public Builder yamlRule(String yamlRule) { instance.setYamlRule(yamlRule); return this; }
        public Builder scopeTeam(String scopeTeam) { instance.setScopeTeam(scopeTeam); return this; }
        public Builder scopeEnvironment(String scopeEnvironment) { instance.setScopeEnvironment(scopeEnvironment); return this; }
        public Builder maxBlastRadius(Double maxBlastRadius) { instance.setMaxBlastRadius(maxBlastRadius); return this; }
        public Builder requireHumanApproval(Boolean requireHumanApproval) { instance.setRequireHumanApproval(requireHumanApproval); return this; }
        public Builder autoSnapshotEnabled(Boolean autoSnapshotEnabled) { instance.setAutoSnapshotEnabled(autoSnapshotEnabled); return this; }
        public PolicyCreateRequest build() { return instance; }
    }
}
