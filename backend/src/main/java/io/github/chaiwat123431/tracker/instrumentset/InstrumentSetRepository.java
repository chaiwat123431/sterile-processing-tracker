package io.github.chaiwat123431.tracker.instrumentset;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

interface InstrumentSetRepository extends JpaRepository<InstrumentSet, Long> {

	Optional<InstrumentSet> findByBarcode(String barcode);

	/** Always in the same order, so that two transactions cannot wait for each other's sets. */
	List<InstrumentSet> findByIdInOrderById(List<Long> ids);

	/** Waits for every running change to one of these sets and blocks new ones. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select s from InstrumentSet s
			where s.id in (select r.setId from ReprocessingRound r where r.sterilizerLoadId = :loadId)
			order by s.id""")
	List<InstrumentSet> lockBySterilizerLoad(Long loadId);

}
