package dev.yogitha.incidentcopilot.chaos;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ChaosStateTest {

    @Test
    void defaultsToNoChaos() {
        ChaosState state = new ChaosState();
        assertThat(state.getExtraLatencyMs()).isZero();
        assertThat(state.getErrorRate()).isZero();
    }

    @Test
    void clampsErrorRateToZeroOneRange() {
        ChaosState state = new ChaosState();
        state.setErrorRate(1.5);
        assertThat(state.getErrorRate()).isEqualTo(1.0);
        state.setErrorRate(-0.5);
        assertThat(state.getErrorRate()).isEqualTo(0.0);
    }

    @Test
    void clampsLatencyToNonNegative() {
        ChaosState state = new ChaosState();
        state.setExtraLatencyMs(-100);
        assertThat(state.getExtraLatencyMs()).isZero();
    }

    @Test
    void resetClearsBothParameters() {
        ChaosState state = new ChaosState();
        state.setExtraLatencyMs(500);
        state.setErrorRate(0.9);
        state.reset();
        assertThat(state.getExtraLatencyMs()).isZero();
        assertThat(state.getErrorRate()).isZero();
    }
}
