package com.fraudflux.audit.repository;

import com.fraudflux.audit.entity.AuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {
    List<AuditEvent> findByTransactionIdOrderByCreatedAtAsc(String transactionId);
}
