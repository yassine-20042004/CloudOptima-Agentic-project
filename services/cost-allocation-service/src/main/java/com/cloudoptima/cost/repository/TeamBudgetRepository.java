package com.cloudoptima.cost.repository;

import com.cloudoptima.cost.model.TeamBudget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TeamBudgetRepository extends JpaRepository<TeamBudget, Long> {

    Optional<TeamBudget> findByTeam(String team);
}
