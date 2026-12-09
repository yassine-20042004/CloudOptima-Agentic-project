package com.cloudoptima.cost.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "team_budgets")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TeamBudget {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String team;

    @Column(nullable = false)
    private Double monthlyBudget;

    @Column(nullable = false)
    private Double currentSpend;

    private String currency;
    private Double alertThresholdPercent;
}
