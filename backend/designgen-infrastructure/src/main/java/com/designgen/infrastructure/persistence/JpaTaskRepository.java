package com.designgen.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.designgen.domain.model.DesignTask;
import com.designgen.domain.repository.TaskRepository;

@Repository
public interface JpaTaskRepository extends TaskRepository, JpaRepository<DesignTask, Long> {}
