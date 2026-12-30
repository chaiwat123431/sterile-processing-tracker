package io.github.chaiwat123431.tracker.audit;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import io.github.chaiwat123431.tracker.user.AppUserRepository;
import io.github.chaiwat123431.tracker.user.LoggedInUser;

@Service
public class AuditLog {

	private final AuditEventRepository events;

	private final AppUserRepository users;

	AuditLog(AuditEventRepository events, AppUserRepository users) {
		this.events = events;
		this.users = users;
	}

	/**
	 * MANDATORY fails when the caller has no transaction. An event can therefore never
	 * be saved apart from the change it describes.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void record(LoggedInUser user, AuditAction action, String entityType, Long entityId,
			Map<String, Object> before, Map<String, Object> after, String reason) {
		events.save(new AuditEvent(users.getReferenceById(user.getId()), action, entityType, entityId.toString(),
				before, after, reason));
	}

	@Transactional(readOnly = true)
	public List<AuditEvent> history(String entityType, Long entityId) {
		return events.findByEntityTypeAndEntityIdOrderById(entityType, entityId.toString());
	}

}
