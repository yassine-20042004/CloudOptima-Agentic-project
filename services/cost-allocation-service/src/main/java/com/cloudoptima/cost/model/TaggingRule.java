package com.cloudoptima.cost.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "tagging_rules")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TaggingRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String ruleName;

    @Column(nullable = false)
    private String resourcePattern;

    @Column(nullable = false)
    private String targetTeam;

    @Column(nullable = false)
    private String targetProduct;

    @Column(nullable = false)
    private String targetCostCenter;

    private String targetEnvironment;
    private Integer priority;
    private Boolean active;
}
