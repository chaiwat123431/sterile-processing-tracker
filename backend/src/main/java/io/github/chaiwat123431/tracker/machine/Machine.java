package io.github.chaiwat123431.tracker.machine;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

@Entity
class Machine implements Persistable<String> {

	@Id
	private String id;

	@Enumerated(EnumType.STRING)
	private MachineType type;

	private String apiKeyHash;

	protected Machine() {
	}

	Machine(String id, MachineType type, String apiKeyHash) {
		this.id = id;
		this.type = type;
		this.apiKeyHash = apiKeyHash;
	}

	@Override
	public String getId() {
		return id;
	}

	MachineType getType() {
		return type;
	}

	/**
	 * Makes save() always insert. Otherwise registering an id twice would replace the key
	 * of the existing machine.
	 */
	@Override
	public boolean isNew() {
		return true;
	}

}
