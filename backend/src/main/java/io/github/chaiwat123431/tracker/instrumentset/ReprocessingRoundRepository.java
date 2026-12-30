package io.github.chaiwat123431.tracker.instrumentset;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

interface ReprocessingRoundRepository extends JpaRepository<ReprocessingRound, Long> {

	List<ReprocessingRound> findBySetIdOrderByRoundNumber(Long setId);

	ReprocessingRound findFirstBySetIdOrderByRoundNumberDesc(Long setId);

	ReprocessingRound findBySetIdAndSterilizerLoadId(Long setId, Long sterilizerLoadId);

	List<ReprocessingRound> findByWasherLoadIdOrderById(Long washerLoadId);

	List<ReprocessingRound> findBySterilizerLoadIdOrderById(Long sterilizerLoadId);

}
