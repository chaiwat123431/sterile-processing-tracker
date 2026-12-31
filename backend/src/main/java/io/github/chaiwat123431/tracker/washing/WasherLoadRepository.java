package io.github.chaiwat123431.tracker.washing;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

interface WasherLoadRepository extends JpaRepository<WasherLoad, Long> {

	/** Raises the version although only the content changes, so a scan and a start conflict. */
	@Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
	@Query("select l from WasherLoad l where l.id = :id")
	Optional<WasherLoad> findToChangeContent(Long id);

	/** Waits for a user who is changing the load, because a washer cannot reload and decide. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select l from WasherLoad l where l.machineId = :machineId and l.status = STARTED")
	Optional<WasherLoad> findStartedAndLock(String machineId);

	Optional<WasherLoad> findByMachineIdAndStatus(String machineId, WasherLoadStatus status);

}
