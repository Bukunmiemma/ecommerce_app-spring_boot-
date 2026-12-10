package com.amazon_backend.order.repositories;
import com.amazon_backend.order.entity.OrderVendorAllocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrderVendorAllocationRepository
        extends JpaRepository<OrderVendorAllocation, Long> {

    List<OrderVendorAllocation> findByOrderId(Long orderId);

    List<OrderVendorAllocation> findByStoreId(Long storeId);
}
