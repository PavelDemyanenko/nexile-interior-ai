package com.designgen.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.designgen.domain.model.Product;
import com.designgen.domain.repository.ProductRepository;

@Repository
public interface JpaProductRepository extends ProductRepository, JpaRepository<Product, Long> {}
