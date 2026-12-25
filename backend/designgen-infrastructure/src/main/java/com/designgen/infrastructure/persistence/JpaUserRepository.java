package com.designgen.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.designgen.domain.model.User;
import com.designgen.domain.repository.UserRepository;

@Repository
public interface JpaUserRepository extends UserRepository, JpaRepository<User, Long> {}
