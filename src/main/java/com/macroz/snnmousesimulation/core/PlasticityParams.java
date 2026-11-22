package com.macroz.snnmousesimulation.core;

/**
 * Parameters of dopamine-modulated STDP.
 */
public record PlasticityParams(Stdp stdp, Dopamine dopamine) {

    public record Stdp(
            double tauPlusMs,
            double tauMinusMs,
            double aPlus,
            double aMinus,
            double tauEligibilityMs,
            double maxWeight
    ) {
    }

    public record Dopamine(double tauMs, double tauBaselineMs, double initialBaseline) {
    }
}
