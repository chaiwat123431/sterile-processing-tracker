package io.github.chaiwat123431.tracker.instrumentset;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

@Entity
class ReprocessingRound {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long setId;

	private int roundNumber;

	private Instant startedAt;

	private Long washerLoadId;

	@Version
	private long version;

	protected ReprocessingRound() {
	}

	ReprocessingRound(Long setId, int roundNumber) {
		this.setId = setId;
		this.roundNumber = roundNumber;
		this.startedAt = Instant.now();
	}

	Long getSetId() {
		return setId;
	}

	int getRoundNumber() {
		return roundNumber;
	}

	Instant getStartedAt() {
		return startedAt;
	}

	Long getWasherLoadId() {
		return washerLoadId;
	}

	void setWasherLoadId(Long washerLoadId) {
		this.washerLoadId = washerLoadId;
	}

}
