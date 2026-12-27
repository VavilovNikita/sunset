package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.repository.OrderItemRepository;
import com.sunsetbeach.repository.OrderRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;

/** More ids than one PostgreSQL statement takes parameters (65,535) - some three years of POS orders. */
@SpringBootTest
class IdBatchesTests extends AbstractIntegrationTest {

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Test
    void moreIdsThanAStatementTakes_areLoadedInParts() {
        List<String> ids = IntStream.range(0, 70_000).mapToObj(i -> "no-such-order-" + i).toList();

        // The reason the class exists: asked for at once, the database refuses the statement.
        assertThatThrownBy(() -> orderItemRepository.findByOrderIdIn(ids)).isInstanceOf(DataAccessException.class);

        assertThat(IdBatches.load(ids, orderItemRepository::findByOrderIdIn)).isEmpty();
        assertThat(IdBatches.load(ids, orderRepository::findAllById)).isEmpty();
    }

    @Test
    void everyIdIsAskedForOnce_inOrder() {
        List<Integer> ids = IntStream.range(0, 2 * IdBatches.SIZE + 3).boxed().toList();
        List<Integer> sizes = new ArrayList<>();

        List<Integer> rows = IdBatches.load(ids, part -> {
            sizes.add(part.size());
            return part;
        });

        assertThat(rows).isEqualTo(ids);
        assertThat(sizes).containsExactly(IdBatches.SIZE, IdBatches.SIZE, 3);
    }

    @Test
    void noIds_asksNothing() {
        assertThat(IdBatches.load(List.<String>of(), ids -> {
            throw new AssertionError("asked the database for nothing");
        })).isEmpty();
    }
}
