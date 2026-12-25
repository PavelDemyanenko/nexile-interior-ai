package com.designgen.domain.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.designgen.domain.model.Order;

public interface OrderRepository extends JpaRepository<Order, Long> {

  Optional<Order> findByOrderId(String orderId);

  List<Order> findByUserIdOrderByCreatedAtDesc(String userId);

  Page<Order> findByUserId(String userId, Pageable pageable);

  List<Order> findByStatus(String status);

  Optional<Order> findByTaskId(String taskId);

  @Query("SELECT o FROM Order o WHERE o.createdAt BETWEEN :start AND :end")
  List<Order> findByCreatedAtBetween(
      @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

  @Query("SELECT o FROM Order o WHERE o.totalAmount >= :amount")
  List<Order> findByTotalAmountGreaterThanEqual(@Param("amount") BigDecimal amount);

  @Query("SELECT SUM(o.totalAmount) FROM Order o WHERE o.userId = :userId")
  BigDecimal getTotalSpentByUser(@Param("userId") String userId);

  @Query("SELECT o FROM Order o WHERE o.status IN ('CREATED', 'PAID', 'PROCESSING')")
  List<Order> findProcessingOrders();

  @Modifying
  @Transactional
  @Query("UPDATE Order o SET o.status = :status WHERE o.orderId = :orderId")
  void updateStatus(@Param("orderId") String orderId, @Param("status") String status);

  long countByStatus(String status);

  long countByUserId(String userId);
}
