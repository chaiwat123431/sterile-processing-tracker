package io.github.chaiwat123431.tracker.sterilizing;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

interface SterilizerLoadRepository extends JpaRepository<SterilizerLoad, Long> {

	/** Raises the version although only the content changes, so a scan and a start conflict. */
	@Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
	@Query("select l from SterilizerLoad l where l.id = :id")
	Optional<SterilizerLoad> findToChangeContent(Long id);

	/** A second recall or indicator result waits here and then sees the first one. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select l from SterilizerLoad l where l.id = :id")
	Optional<SterilizerLoad> findAndLock(Long id);

	/**
	 * Loads of the same sterilizer with no passed indicator between them and the given load.
	 * After a failed cycle all sets went back, so there is nothing to review.
	 */
	@Query("""
			select l from SterilizerLoad l
			where l.machineId = :machineId and l.id <> :id
			  and l.status in (STARTED, PASSED)
			  and (l.indicatorResult is null or l.indicatorResult <> PASS)
			  and not exists (
			    select p from SterilizerLoad p
			    where p.machineId = :machineId and p.indicatorResult = PASS
			      and ((p.startedAt > l.startedAt and p.startedAt < :startedAt)
			        or (p.startedAt < l.startedAt and p.startedAt > :startedAt)))
			order by l.startedAt""")
	List<SterilizerLoad> findToReview(Long id, String machineId, Instant startedAt);

}
