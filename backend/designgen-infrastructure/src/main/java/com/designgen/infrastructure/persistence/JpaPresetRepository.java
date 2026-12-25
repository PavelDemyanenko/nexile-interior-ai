package com.designgen.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.designgen.domain.model.DesignPreset;
import com.designgen.domain.repository.PresetRepository;

@Repository
public interface JpaPresetRepository extends PresetRepository, JpaRepository<DesignPreset, Long> {}
