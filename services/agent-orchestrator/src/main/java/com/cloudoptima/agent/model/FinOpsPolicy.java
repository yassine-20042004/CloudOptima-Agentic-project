package com.cloudoptima.agent.model;

import jakarta.persistence.*;

@Entity
@Table(name = "finops_policies")
public class FinOpsPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String policyName;

    @Column(nullable = false, length = 2000)
    private String yamlRule;

    private String scopeTeam;
    private String scopeEnvironment;
    private Double maxBlastRadius;
    private Boolean requireHumanApproval;
    private Boolean autoSnapshotEnabled;
    private Boolean active;

    public FinOpsPolicy() {}

    public static Builder builder() {
        return new Builder();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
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
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }

    public static final class Builder {
        private final FinOpsPolicy instance = new FinOpsPolicy();

        public Builder id(Long id) { instance.setId(id); return this; }
        public Builder policyName(String policyName) { instance.setPolicyName(policyName); return this; }
        public Builder yamlRule(String yamlRule) { instance.setYamlRule(yamlRule); return this; }
        public Builder scopeTeam(String scopeTeam) { instance.setScopeTeam(scopeTeam); return this; }
        public Builder scopeEnvironment(String scopeEnvironment) { instance.setScopeEnvironment(scopeEnvironment); return this; }
        public Builder maxBlastRadius(Double maxBlastRadius) { instance.setMaxBlastRadius(maxBlastRadius); return this; }
        public Builder requireHumanApproval(Boolean requireHumanApproval) { instance.setRequireHumanApproval(requireHumanApproval); return this; }
        public Builder autoSnapshotEnabled(Boolean autoSnapshotEnabled) { instance.setAutoSnapshotEnabled(autoSnapshotEnabled); return this; }
        public Builder active(Boolean active) { instance.setActive(active); return this; }
        public FinOpsPolicy build() { return instance; }
    }
}
