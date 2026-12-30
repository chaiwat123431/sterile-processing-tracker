package io.github.chaiwat123431.tracker.sterilizing;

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

}
