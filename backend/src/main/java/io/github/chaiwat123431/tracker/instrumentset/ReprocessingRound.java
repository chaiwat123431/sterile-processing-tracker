package io.github.chaiwat123431.tracker.instrumentset;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

	@Enumerated(EnumType.STRING)
	private InspectionResult inspectionResult;

	private Long sterilizerLoadId;

	private String caseReference;

	private Instant usedAt;

	@Version
	private long version;

	protected ReprocessingRound() {
	}

	ReprocessingRound(Long setId, int roundNumber) {
		this.setId = setId;
		this.roundNumber = roundNumber;
		this.startedAt = Instant.now();
	}

	Long getId() {
		return id;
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

	Long getLoadId(LoadType type) {
		return type == LoadType.WASHER ? washerLoadId : sterilizerLoadId;
	}

	void setLoadId(LoadType type, Long loadId) {
		if (type == LoadType.WASHER) {
			washerLoadId = loadId;
		}
		else {
			sterilizerLoadId = loadId;
		}
	}

	InspectionResult getInspectionResult() {
		return inspectionResult;
	}

	void setInspectionResult(InspectionResult inspectionResult) {
		this.inspectionResult = inspectionResult;
	}

	void use(String caseReference) {
		this.caseReference = caseReference;
		this.usedAt = Instant.now();
	}

	String getCaseReference() {
		return caseReference;
	}

	Instant getUsedAt() {
		return usedAt;
	}

}
