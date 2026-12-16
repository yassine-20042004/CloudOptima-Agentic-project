package com.cloudoptima.agent.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "finops_policies")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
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
}
