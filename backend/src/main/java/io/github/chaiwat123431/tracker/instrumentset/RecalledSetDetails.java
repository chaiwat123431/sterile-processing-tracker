package io.github.chaiwat123431.tracker.instrumentset;

import java.time.Instant;

/** One set in a recall report. */
public record RecalledSetDetails(String barcode, String name, RecallCategory category, int affectedRound,
		Position atRecall, Position now, String caseReference, Instant usedAt) {

	public record Position(SetState state, int round) {
	}

}
