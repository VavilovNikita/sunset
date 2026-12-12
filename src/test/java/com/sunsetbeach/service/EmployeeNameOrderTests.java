package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The roster, the attendance screens and the exports list employees in this order: names ignoring case. */
class EmployeeNameOrderTests {

    @Test
    void lowercaseNamesAreNotSortedBehindEveryCapital() {
        List<String> names = new ArrayList<>(List.of("tee", "Bob", "admin", "Anna", "Zoe"));
        names.sort(RosterService.EMPLOYEE_NAME_ORDER);
        assertThat(names).containsExactly("admin", "Anna", "Bob", "tee", "Zoe");
    }

    @Test
    void namesDifferingOnlyInCaseKeepAStableOrder() {
        List<String> names = new ArrayList<>(List.of("bob", "Bob"));
        names.sort(RosterService.EMPLOYEE_NAME_ORDER);
        assertThat(names).containsExactly("Bob", "bob");
    }
}
