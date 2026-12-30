package io.github.chaiwat123431.tracker.machine;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface MachineRepository extends JpaRepository<Machine, String> {

	Optional<Machine> findByApiKeyHash(String apiKeyHash);

	boolean existsByIdAndType(String id, MachineType type);

}
