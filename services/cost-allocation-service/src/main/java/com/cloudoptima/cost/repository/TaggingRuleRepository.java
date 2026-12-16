package com.cloudoptima.cost.repository;

import com.cloudoptima.cost.model.TaggingRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TaggingRuleRepository extends JpaRepository<TaggingRule, Long> {

    List<TaggingRule> findByActiveTrue();
}
