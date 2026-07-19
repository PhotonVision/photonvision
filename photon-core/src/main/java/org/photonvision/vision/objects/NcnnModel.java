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

import java.io.File;
import java.nio.file.Path;
import org.photonvision.common.configuration.NeuralNetworkModelManager.Family;
import org.photonvision.common.configuration.NeuralNetworkModelManager.Version;
import org.photonvision.common.configuration.NeuralNetworkModelsSettings.ModelProperties;

public class NcnnModel implements Model {
    public static final String PARAM_EXTENSION = ".ncnn.param";
    public static final String BIN_EXTENSION = ".ncnn.bin";

    public final File paramFile;
    public final File binFile;
    public final ModelProperties properties;

    /**
     * NCNN model constructor.
     *
     * @param properties The properties of the model. {@code modelPath} must point at the {@code
     *     .ncnn.param} file; a matching {@code .ncnn.bin} must exist beside it.
     * @throws IllegalArgumentException if the model files or metadata are invalid
     */
    public NcnnModel(ModelProperties properties) throws IllegalArgumentException {
        if (properties.family() != Family.NCNN) {
            throw new IllegalArgumentException("Model family must be NCNN");
        }

        if (properties.labels() == null || properties.labels().isEmpty()) {
            throw new IllegalArgumentException("Labels must be provided");
        }

        if (properties.resolutionWidth() <= 0 || properties.resolutionHeight() <= 0) {
            throw new IllegalArgumentException("Resolution must be greater than 0");
        }

        if (properties.version() != Version.YOLOV8
                && properties.version() != Version.YOLOV11) {
            throw new IllegalArgumentException("Model version must be YOLOV8 or YOLOV11");
        }

        Path paramPath = properties.modelPath();
        String paramName = paramPath.getFileName().toString();
        if (!paramName.endsWith(PARAM_EXTENSION)) {
            throw new IllegalArgumentException(
                    "NCNN model path must end with " + PARAM_EXTENSION + ": " + paramName);
        }

        Path binPath = pairedBinPath(paramPath);
        paramFile = paramPath.toFile();
        binFile = binPath.toFile();

        if (!paramFile.exists()) {
            throw new IllegalArgumentException("Model param file does not exist: " + paramFile);
        }
        if (!binFile.exists()) {
            throw new IllegalArgumentException("Model bin file does not exist: " + binFile);
        }

        this.properties = properties;
    }

    public static Path pairedBinPath(Path paramFilePath) {
        String fileName = paramFilePath.getFileName().toString();
        if (!fileName.endsWith(NcnnModel.PARAM_EXTENSION)) {
            throw new IllegalArgumentException(
                    "NCNN model path must end with " + NcnnModel.PARAM_EXTENSION + ": " + fileName);
        }
        String reqName =
                fileName.substring(0, fileName.length() - NcnnModel.PARAM_EXTENSION.length()) + NcnnModel.BIN_EXTENSION;
        return paramFilePath.resolveSibling(reqName);
    }

    /** True when both paths share the same basename and use the NCNN extensions. */
    public static boolean isMatchingPair(String paramName, String binName) {
        if (paramName == null || binName == null) {
            return false;
        }

        if (!paramName.endsWith(PARAM_EXTENSION) || !binName.endsWith(BIN_EXTENSION)) {
            return false;
        }
        String paramBase = paramName.substring(0, paramName.length() - PARAM_EXTENSION.length());
        String binBase = binName.substring(0, binName.length() - BIN_EXTENSION.length());
        return paramBase.equals(binBase);
    }

    @Override
    public Path getPath() {
        return properties.modelPath();
    }

    @Override
    public String getNickname() {
        return properties.nickname();
    }

    @Override
    public Family getFamily() {
        return properties.family();
    }

    @Override
    public ModelProperties getProperties() {
        return properties;
    }

    @Override
    public ObjectDetector load() {
        return new NcnnObjectDetector(this);
    }

    @Override
    public String toString() {
        return "NcnnModel{"
                + "paramFile="
                + paramFile
                + ", binFile="
                + binFile
                + ", properties="
                + properties
                + '}';
    }
}
