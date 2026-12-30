package io.github.chaiwat123431.tracker.instrumentset;

import io.github.chaiwat123431.tracker.user.Role;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

@Entity
class InstrumentSet {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String barcode;

	private String name;

	@Enumerated(EnumType.STRING)
	private SetState state;

	@Version
	private long version;

	protected InstrumentSet() {
	}

	InstrumentSet(String barcode, String name) {
		this.barcode = barcode;
		this.name = name;
		this.state = SetState.DECONTAMINATION;
	}

	// These two methods are the only way to change the state, so the transition
	// rules cannot be skipped.

	void changeState(SetState to, Role role, String reason) {
		SetTransitions.checkByUser(state, to, role, reason);
		state = to;
	}

	void changeStateByLoad(SetState to) {
		SetTransitions.checkByLoad(state, to);
		state = to;
	}

	Long getId() {
		return id;
	}

	String getBarcode() {
		return barcode;
	}

	String getName() {
		return name;
	}

	SetState getState() {
		return state;
	}

	long getVersion() {
		return version;
	}

}
