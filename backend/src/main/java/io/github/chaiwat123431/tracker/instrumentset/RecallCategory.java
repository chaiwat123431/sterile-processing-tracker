package io.github.chaiwat123431.tracker.instrumentset;

/** What a recall means for a set, most urgent first. */
public enum RecallCategory {

	/** Still in use in the case it was issued to after the recalled load. */
	IN_USE,
	/** Was used after the recalled load and has come back. */
	USED_AND_RETURNED,
	/** Was in storage and was moved to quarantine by the recall. */
	QUARANTINED,
	/** Had left storage before the recall without being used. */
	RETURNED_UNUSED

}
