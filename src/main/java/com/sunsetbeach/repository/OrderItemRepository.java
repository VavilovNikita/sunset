package com.sunsetbeach.repository;

import com.sunsetbeach.entity.OrderItemEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderItemRepository extends JpaRepository<OrderItemEntity, String> {

    /** In the order the lines were added: without it a changed line jumped to the end of the ticket on screen and on paper. {@code lineNo} keeps one basket's lines apart. */
    @Query("select i from OrderItemEntity i where i.orderId = :orderId order by i.createdAt, i.lineNo")
    List<OrderItemEntity> findByOrderId(@Param("orderId") String orderId);

    @Query("select i from OrderItemEntity i where i.orderId in :orderIds order by i.createdAt, i.lineNo")
    List<OrderItemEntity> findByOrderIdIn(@Param("orderIds") Collection<String> orderIds);

    Optional<OrderItemEntity> findByIdAndOrderId(String id, String orderId);

    boolean existsByOrderId(String orderId);
}
