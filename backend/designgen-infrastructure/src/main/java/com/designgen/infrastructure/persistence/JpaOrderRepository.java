package com.designgen.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.designgen.domain.model.Order;
import com.designgen.domain.repository.OrderRepository;

@Repository
public interface JpaOrderRepository extends OrderRepository, JpaRepository<Order, Long> {}
