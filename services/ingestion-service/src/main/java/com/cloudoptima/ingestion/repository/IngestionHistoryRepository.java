package com.cloudoptima.ingestion.repository;

import com.cloudoptima.ingestion.model.IngestionCollectionHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface IngestionHistoryRepository extends JpaRepository<IngestionCollectionHistory, Long> {

    List<IngestionCollectionHistory> findAllByOrderByCollectedAtDescIdDesc();
}
