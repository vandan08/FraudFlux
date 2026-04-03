package com.fraudflux.audit.repository;

import com.fraudflux.audit.entity.TransactionSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TransactionSummaryRepository extends JpaRepository<TransactionSummary, String> {
    List<TransactionSummary> findAllByOrderByCreatedAtDesc();
}
