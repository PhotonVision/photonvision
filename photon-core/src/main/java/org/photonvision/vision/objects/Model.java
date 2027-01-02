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

package org.photonvision.vision.objects;

import java.nio.file.Path;
import org.photonvision.common.configuration.NeuralNetworkModelManager.Family;
import org.photonvision.common.configuration.NeuralNetworkModelsSettings.ModelProperties;

public abstract class Model {
    public final ModelProperties properties;

    protected Model(ModelProperties properties) {
        this.properties = properties;
    }

    public abstract ObjectDetector load();

    /**
     * Gets the path to the model file. This is being used as a UID.
     *
     * @return the path to the model file (for use as a UID)
     */
    public Path getPath() {
        return properties.modelPath();
    }

    public String getNickname() {
        return properties.nickname();
    }

    public Family getFamily() {
        return properties.family();
    }

    public ModelProperties getProperties() {
        return properties;
    }
}
