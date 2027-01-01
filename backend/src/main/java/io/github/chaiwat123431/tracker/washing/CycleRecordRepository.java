package io.github.chaiwat123431.tracker.washing;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

interface CycleRecordRepository extends JpaRepository<CycleRecord, String> {

	/**
	 * Returns 0 when the cycleId already exists. If another transaction is inserting the
	 * same id, PostgreSQL waits for it to finish first.
	 */
	@Modifying
	@Query(nativeQuery = true, value = """
			INSERT INTO cycle_record (cycle_id, machine_id, cycle_started_at, result, content, received_at)
			VALUES (:cycleId, :machineId, :cycleStartedAt, :result, CAST(:content AS jsonb), :receivedAt)
			ON CONFLICT (cycle_id) DO NOTHING""")
	int insertIfNew(String cycleId, String machineId, Instant cycleStartedAt, String result, String content,
			Instant receivedAt);

	@Query(nativeQuery = true,
			value = "SELECT content = CAST(:content AS jsonb) FROM cycle_record WHERE cycle_id = :cycleId")
	boolean hasContent(String cycleId, String content);

	/** A second review waits here and then sees the first one. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from CycleRecord r where r.cycleId = :cycleId")
	Optional<CycleRecord> findAndLock(String cycleId);

	@EntityGraph(attributePaths = "reviewedBy")
	List<CycleRecord> findByWasherLoadIdIsNullOrderByReceivedAtDesc();

}
