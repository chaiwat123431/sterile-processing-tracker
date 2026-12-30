package io.github.chaiwat123431.tracker.instrumentset;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface InstrumentSetRepository extends JpaRepository<InstrumentSet, Long> {

	Optional<InstrumentSet> findByBarcode(String barcode);

}
