package io.github.chaiwat123431.tracker.audit;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

/** Offers no update or delete. The database trigger is the real protection. */
interface AuditEventRepository extends Repository<AuditEvent, Long> {

	AuditEvent save(AuditEvent event);

	@EntityGraph(attributePaths = "user")
	List<AuditEvent> findByEntityTypeAndEntityIdOrderById(String entityType, String entityId);

}
