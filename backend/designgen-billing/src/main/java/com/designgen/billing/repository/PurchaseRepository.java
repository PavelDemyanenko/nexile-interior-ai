package com.designgen.billing.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.designgen.billing.model.StoreProduct;
import com.designgen.billing.model.Purchase;

@Repository
public interface PurchaseRepository extends JpaRepository<Purchase, Long> {
    Optional<Purchase> findByInvoiceId(String invoiceId);

    Optional<Purchase> findFirstByUserIdAndProductTypeAndStatusOrderByIdDesc(
            String userId, StoreProduct.StoreProductType productType, String status);

    Optional<Purchase> findFirstByUserIdAndProductTypeAndStatusAndProductIdNotOrderByIdDesc(
            String userId, StoreProduct.StoreProductType productType, String status, String productId);
}
