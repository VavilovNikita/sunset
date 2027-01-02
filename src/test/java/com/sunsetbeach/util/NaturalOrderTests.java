package com.sunsetbeach.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class NaturalOrderTests {

    @Test
    void numbersAreReadAsNumbersAndCaseDoesNotCount() {
        List<String> labels = new ArrayList<>(Arrays.asList("A10", "b1", "A2", null, "A1", "Room 10", "room 9", "101", "99", "1002"));
        labels.sort(NaturalOrder.INSTANCE);
        assertThat(labels).containsExactly("99", "101", "1002", "A1", "A2", "A10", "b1", "room 9", "Room 10", null);
    }

    @Test
    void labelsThatReadTheSameStillHaveOneOrder() {
        List<String> one = new ArrayList<>(List.of("a1", "A1", "A01"));
        List<String> other = new ArrayList<>(List.of("A01", "a1", "A1"));
        one.sort(NaturalOrder.INSTANCE);
        other.sort(NaturalOrder.INSTANCE);
        assertThat(one).isEqualTo(other);
    }

    @Test
    void aNumberLongerThanALongIsNotAnError() {
        assertThat(NaturalOrder.INSTANCE.compare("9", "99999999999999999999999999")).isNegative();
    }
}
