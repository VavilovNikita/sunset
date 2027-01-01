package com.sunsetbeach.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.error.ValidationException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTextTests {

    @Test
    void anAmountThatDoesNotFitTheColumn_isRefusedOnItsField_alsoWrittenAsAnExponent() {
        for (String tooLarge : new String[] {"100000000", "99999999.991", "1e12", "1e1000000000", "-100000000"}) {
            assertThatThrownBy(() -> MoneyText.exactToSatang("price", new BigDecimal(tooLarge)))
                    .as(tooLarge)
                    .isInstanceOf(ValidationException.class)
                    .hasMessageContaining(MoneyText.TOO_LARGE);
            assertThatThrownBy(() -> MoneyText.parse("price", tooLarge)).as(tooLarge).isInstanceOf(ValidationException.class);
        }
    }

    @Test
    void whatFits_staysAsItWas() {
        assertThat(MoneyText.parse("price", "99999999.99")).isEqualByComparingTo(MoneyText.MAX);
        assertThat(MoneyText.parse("price", "-500")).isEqualTo(new BigDecimal("-500.00"));
        assertThat(MoneyText.parse("price", "0e50")).isEqualTo(new BigDecimal("0.00"));
        assertThat(MoneyText.parse("price", "000000000150.50")).isEqualTo(new BigDecimal("150.50"));
    }
}
