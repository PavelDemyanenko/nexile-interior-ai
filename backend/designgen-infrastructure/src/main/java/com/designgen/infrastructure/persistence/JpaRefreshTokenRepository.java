package com.designgen.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.designgen.domain.model.RefreshToken;
import com.designgen.domain.repository.RefreshTokenRepository;

@Repository
public interface JpaRefreshTokenRepository extends RefreshTokenRepository, JpaRepository<RefreshToken, Long> {}
