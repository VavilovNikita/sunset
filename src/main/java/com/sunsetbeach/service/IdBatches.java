package com.sunsetbeach.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/**
 * Loads rows by a list of ids that grows with the hotel's history. A PostgreSQL statement takes at most 65,535
 * parameters, and {@code ... where id in (:ids)} is one parameter per id: about three years of POS orders in one
 * request (the unfiltered orders list, a sales report or the revenue export over a long range) were a 500.
 */
final class IdBatches {

    static final int SIZE = 10_000;

    private IdBatches() {}

    static <K, T> List<T> load(Collection<K> ids, Function<List<K>, ? extends List<T>> query) {
        List<K> all = List.copyOf(ids);
        if (all.size() <= SIZE) {
            return all.isEmpty() ? List.of() : query.apply(all);
        }
        List<T> rows = new ArrayList<>();
        for (int from = 0; from < all.size(); from += SIZE) {
            rows.addAll(query.apply(all.subList(from, Math.min(from + SIZE, all.size()))));
        }
        return rows;
    }
}
