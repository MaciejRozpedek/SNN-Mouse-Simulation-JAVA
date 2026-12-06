package com.macroz.snnmousesimulation.api;

import com.macroz.snnmousesimulation.service.SimulationEngine;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SimulationController.class)
class SimulationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SimulationEngine simulationEngine;

    @Test
    void returnsStrategyParameterMetadataForInputsOutputsAndReactions() throws Exception {
        mockMvc.perform(get("/api/config/strategies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inputs.GAUSSIAN_VISION.name").value("Gaussian Vision"))
                .andExpect(jsonPath("$.inputs.GAUSSIAN_VISION.params[0].key").value("fov"))
                .andExpect(jsonPath("$.inputs.GAUSSIAN_VISION.params[0].name").value("Field of View"))
                .andExpect(jsonPath("$.inputs.GAUSSIAN_VISION.params[0].type").value("NUMBER"))
                .andExpect(jsonPath("$.inputs.GAUSSIAN_VISION.params[0].description").value("Field of view in degrees."))
                .andExpect(jsonPath("$.inputs.GAUSSIAN_VISION.params[0].required").value(false))
                .andExpect(jsonPath("$.inputs.GAUSSIAN_VISION.params[0].defaultValue").value(120.0))
                .andExpect(jsonPath("$.inputs.GAUSSIAN_VISION.params[0].range.min").value(0.0))
                .andExpect(jsonPath("$.inputs.GAUSSIAN_VISION.params[0].range.minInclusive").value(false))
                .andExpect(jsonPath("$.inputs.GAUSSIAN_VISION.params[0].range.max").doesNotExist())
                .andExpect(jsonPath("$.inputs.GAUSSIAN_VISION.params[0].enumValues").doesNotExist())
                .andExpect(jsonPath("$.inputs.TONIC_NOISE.name").value("Tonic Noise"))
                .andExpect(jsonPath("$.inputs.TONIC_NOISE.params[2].key").value("allow_negative"))
                .andExpect(jsonPath("$.inputs.TONIC_NOISE.params[2].name").value("Allow Negative"))
                .andExpect(jsonPath("$.inputs.TONIC_NOISE.params[2].type").value("BOOLEAN"))
                .andExpect(jsonPath("$.inputs.TONIC_NOISE.params[2].required").value(false))
                .andExpect(jsonPath("$.inputs.TONIC_NOISE.params[2].defaultValue").value(false))
                .andExpect(jsonPath("$.inputs.TONIC_NOISE.params[3].key").value("seed"))
                .andExpect(jsonPath("$.inputs.TONIC_NOISE.params[3].required").value(false))
                .andExpect(jsonPath("$.inputs.TONIC_NOISE.params[3].defaultValue").doesNotExist())
                .andExpect(jsonPath("$.inputs.OU_NOISE.name").value("Ornstein-Uhlenbeck Noise"))
                .andExpect(jsonPath("$.inputs.OU_NOISE.params[3].key").value("neighbor_correlation"))
                .andExpect(jsonPath("$.inputs.OU_NOISE.params[3].range.min").value(0.0))
                .andExpect(jsonPath("$.inputs.OU_NOISE.params[3].range.minInclusive").value(true))
                .andExpect(jsonPath("$.inputs.OU_NOISE.params[3].range.max").value(1.0))
                .andExpect(jsonPath("$.inputs.OU_NOISE.params[3].range.maxInclusive").value(false))
                .andExpect(jsonPath("$.outputs.POPULATION_DRIVE.name").value("Population Drive"))
                .andExpect(jsonPath("$.outputs.POPULATION_DRIVE.params[0].key").value("speed"))
                .andExpect(jsonPath("$.outputs.FORWARD_DRIVE.name").value("Forward Drive"))
                .andExpect(jsonPath("$.outputs.FORWARD_DRIVE.params[0].key").value("speedPerSecond"))
                .andExpect(jsonPath("$.outputs.TURN_LEFT.name").value("Turn Left"))
                .andExpect(jsonPath("$.outputs.TURN_RIGHT.name").value("Turn Right"))
                .andExpect(jsonPath("$.reactions.DOPAMINE_ON_EAT.name").value("Dopamine On Eat"))
                .andExpect(jsonPath("$.reactions.DOPAMINE_ON_EAT.params[0].key").value("object"))
                .andExpect(jsonPath("$.reactions.DOPAMINE_ON_EAT.params[0].type").value("ENUM"))
                .andExpect(jsonPath("$.reactions.DOPAMINE_ON_EAT.params[1].key").value("amount"))
                .andExpect(jsonPath("$.reactions.DOPAMINE_ON_EAT.params[1].required").value(true))
                .andExpect(jsonPath("$.reactions.DOPAMINE_ON_EAT.params[1].defaultValue").doesNotExist());
    }
}
