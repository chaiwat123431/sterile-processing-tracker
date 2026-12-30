package io.github.chaiwat123431.tracker.instrumentset;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** Where a set was at the moment its load was recalled. Never changes. */
@Entity
@Immutable
class RecalledSet {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** The round that used the recalled load. */
	private Long roundId;

	@Enumerated(EnumType.STRING)
	private SetState stateAtRecall;

	/** The round the set was in, which can be a later one. */
	private int roundAtRecall;

	protected RecalledSet() {
	}

	RecalledSet(Long roundId, SetState stateAtRecall, int roundAtRecall) {
		this.roundId = roundId;
		this.stateAtRecall = stateAtRecall;
		this.roundAtRecall = roundAtRecall;
	}

	SetState getStateAtRecall() {
		return stateAtRecall;
	}

	int getRoundAtRecall() {
		return roundAtRecall;
	}

}
