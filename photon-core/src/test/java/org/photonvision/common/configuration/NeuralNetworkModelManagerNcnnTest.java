/*
 * Copyright (C) Photon Vision.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.photonvision.common.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.photonvision.common.configuration.NeuralNetworkModelManager.Family;
import org.photonvision.common.hardware.Platform;

public class NeuralNetworkModelManagerNcnnTest {
    @Test
    void linux64EnablesNcnnBackend() {
        Platform.overridePlatform(Platform.LINUX_64);
        var manager = NeuralNetworkModelManager.getInstance(true);
        assertTrue(manager.getSupportedBackends().contains("NCNN"));
        assertEquals(Family.NCNN.extension(), ".ncnn.param");
    }

    @Test
    void rk3588KeepsRknnWithoutNcnn() {
        Platform.overridePlatform(Platform.LINUX_RK3588_64);
        var manager = NeuralNetworkModelManager.getInstance(true);
        assertTrue(manager.getSupportedBackends().contains("RKNN"));
        assertFalse(manager.getSupportedBackends().contains("NCNN"));
    }

    @Test
    void qcs6490KeepsRubikWithoutNcnn() {
        Platform.overridePlatform(Platform.LINUX_QCS6490);
        var manager = NeuralNetworkModelManager.getInstance(true);
        assertTrue(manager.getSupportedBackends().contains("RUBIK"));
        assertFalse(manager.getSupportedBackends().contains("NCNN"));
    }
}
