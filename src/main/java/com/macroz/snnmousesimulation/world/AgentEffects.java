package com.macroz.snnmousesimulation.world;
import com.macroz.snnmousesimulation.world.Agent;

/**
 * Changes that agent strategies (outputs and reactions) may apply to their agent.
 */
public interface AgentEffects {
    double getAngle();

    void move(double distance, double rotationRadians);

    void injectDopamine(double amount);
}
