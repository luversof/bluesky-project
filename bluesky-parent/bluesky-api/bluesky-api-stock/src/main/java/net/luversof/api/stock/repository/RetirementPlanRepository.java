package net.luversof.api.stock.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.CrudRepository;

import net.luversof.api.stock.domain.RetirementPlan;

public interface RetirementPlanRepository extends CrudRepository<RetirementPlan, UUID> {

  /** uk_retirementPlan_userId 인덱스를 탄다. */
  Optional<RetirementPlan> findByUserId(UUID userId);
}
