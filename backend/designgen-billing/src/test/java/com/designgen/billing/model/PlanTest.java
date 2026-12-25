package com.designgen.billing.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.designgen.domain.model.Resolution;

@DisplayName("Plan enum unit tests")
class PlanTest {

    @Test
    @DisplayName("START: tier=0, 2K max, price=1390, 10 fast")
    void shouldHaveCorrectStartAttributes() {
        assertThat(Plan.START.getMonthlyPrice()).isEqualTo(1390.0);
        assertThat(Plan.START.getCreditsPerMonth()).isEqualTo(80);
        assertThat(Plan.START.getFastLimit()).isEqualTo(10);
        assertThat(Plan.START.getMaxResolution()).isEqualTo(Resolution.RES_2K);
    }

    @Test
    @DisplayName("PROFI: tier=1, 2K max, price=4490, 150 fast")
    void shouldHaveCorrectProfiAttributes() {
        assertThat(Plan.PROFI.getMonthlyPrice()).isEqualTo(4490.0);
        assertThat(Plan.PROFI.getCreditsPerMonth()).isEqualTo(300);
        assertThat(Plan.PROFI.getFastLimit()).isEqualTo(150);
        assertThat(Plan.PROFI.getMaxResolution()).isEqualTo(Resolution.RES_2K);
    }

    @Test
    @DisplayName("STUDIO: tier=2, 4K max, price=9090, 400 fast")
    void shouldHaveCorrectStudioAttributes() {
        assertThat(Plan.STUDIO.getMonthlyPrice()).isEqualTo(9090.0);
        assertThat(Plan.STUDIO.getCreditsPerMonth()).isEqualTo(800);
        assertThat(Plan.STUDIO.getFastLimit()).isEqualTo(400);
        assertThat(Plan.STUDIO.getMaxResolution()).isEqualTo(Resolution.RES_4K);
    }

    @Test
    @DisplayName("isHigherThan: STUDIO > PROFI > START")
    void shouldCompareTiersCorrectly() {
        assertThat(Plan.STUDIO.isHigherThan(Plan.PROFI)).isTrue();
        assertThat(Plan.STUDIO.isHigherThan(Plan.START)).isTrue();
        assertThat(Plan.PROFI.isHigherThan(Plan.START)).isTrue();

        assertThat(Plan.START.isHigherThan(Plan.PROFI)).isFalse();
        assertThat(Plan.START.isHigherThan(Plan.STUDIO)).isFalse();
        assertThat(Plan.PROFI.isHigherThan(Plan.STUDIO)).isFalse();
    }

    @Test
    @DisplayName("isLowerThan: START < PROFI < STUDIO")
    void shouldCompareLowerTiersCorrectly() {
        assertThat(Plan.START.isLowerThan(Plan.PROFI)).isTrue();
        assertThat(Plan.START.isLowerThan(Plan.STUDIO)).isTrue();
        assertThat(Plan.PROFI.isLowerThan(Plan.STUDIO)).isTrue();

        assertThat(Plan.STUDIO.isLowerThan(Plan.PROFI)).isFalse();
        assertThat(Plan.STUDIO.isLowerThan(Plan.START)).isFalse();
        assertThat(Plan.PROFI.isLowerThan(Plan.START)).isFalse();
    }

    @Test
    @DisplayName("isHigherThan: same plan → false (not strictly higher)")
    void shouldReturnFalseForSamePlanIsHigher() {
        assertThat(Plan.START.isHigherThan(Plan.START)).isFalse();
        assertThat(Plan.PROFI.isHigherThan(Plan.PROFI)).isFalse();
        assertThat(Plan.STUDIO.isHigherThan(Plan.STUDIO)).isFalse();
    }

    @Test
    @DisplayName("isLowerThan: same plan → false (not strictly lower)")
    void shouldReturnFalseForSamePlanIsLower() {
        assertThat(Plan.START.isLowerThan(Plan.START)).isFalse();
        assertThat(Plan.PROFI.isLowerThan(Plan.PROFI)).isFalse();
        assertThat(Plan.STUDIO.isLowerThan(Plan.STUDIO)).isFalse();
    }

    @Test
    @DisplayName("FREE: below START, no monthly credits, not paid")
    void shouldHaveFreePlanBelowStart() {
        assertThat(Plan.FREE.getCreditsPerMonth()).isZero();
        assertThat(Plan.FREE.isPaid()).isFalse();
        assertThat(Plan.START.isPaid()).isTrue();
        assertThat(Plan.FREE.isLowerThan(Plan.START)).isTrue();
        assertThat(Plan.START.isHigherThan(Plan.FREE)).isTrue();
    }
}
