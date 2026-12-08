package com.pedidos360.report.repository;

import com.pedidos360.report.model.ReportOrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ReportOrderItemRepository extends JpaRepository<ReportOrderItem, Long> {

    List<ReportOrderItem> findByOrderIdIn(Collection<Long> orderIds);

    boolean existsByOrderId(Long orderId);
}
