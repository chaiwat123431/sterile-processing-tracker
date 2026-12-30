package io.github.chaiwat123431.tracker.instrumentset;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

@Entity
class ReprocessingRound {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long setId;

	private int roundNumber;

	private Instant startedAt;

	protected ReprocessingRound() {
	}

	ReprocessingRound(Long setId, int roundNumber) {
		this.setId = setId;
		this.roundNumber = roundNumber;
		this.startedAt = Instant.now();
	}

	int getRoundNumber() {
		return roundNumber;
	}

	Instant getStartedAt() {
		return startedAt;
	}

}
