package com.duoc.order.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.duoc.order.model.PurchaseOrder;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {

    @EntityGraph(attributePaths = "items")
    List<PurchaseOrder> findByUsernameOrderByOrderDateDesc(String username);

    @EntityGraph(attributePaths = "items")
    List<PurchaseOrder> findAllByOrderByOrderDateDesc();
}
