package io.github.chaiwat123431.tracker.instrumentset;

import org.springframework.data.repository.Repository;

interface RecalledSetRepository extends Repository<RecalledSet, Long> {

	RecalledSet save(RecalledSet recalledSet);

	RecalledSet findByRoundId(Long roundId);

}
