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

import java.util.ArrayList;
import java.util.List;
import org.opencv.core.Mat;
import org.photonvision.common.logging.LogGroup;
import org.photonvision.common.logging.Logger;
import org.photonvision.ncnn.NcnnJNI;
import org.photonvision.vision.pipe.impl.NeuralNetworkPipeResult;

public class NcnnObjectDetector extends AbstractObjectDetector<NcnnModel> {
    private static final Logger logger = new Logger(NcnnObjectDetector.class, LogGroup.General);

    /** Pointer to the native object */
    private final long ptr;

    /**
     * Creates a new NCNN detector from the given model.
     *
     * @param model The model to create the detector from.
     */
    public NcnnObjectDetector(NcnnModel model) {
        super(model);
        int width = model.properties.resolutionWidth();
        int height = model.properties.resolutionHeight();

        if (width != height) {
            throw new RuntimeException(
                    "Failed to create detector - make sure width and height input dimension are equal!");
        }

        try {
            ptr =
                    NcnnJNI.create(
                            model.binFile.getPath(),
                            model.paramFile.getPath(),
                            height,
                            model.properties.version().ordinal());
        } catch (Exception e) {
            logger.error("Failed to create detector from path " + model.paramFile.getPath(), e);
            throw new RuntimeException(
                    "Failed to create detector from path " + model.paramFile.getPath(), e);
        }

        if (ptr == 0) {
            logger.error(
                    "Failed to create detector from path "
                            + model.paramFile.getPath()
                            + ". Please ensure the model is valid and compatible with the NCNN backend.");
            throw new RuntimeException(
                    "Failed to create detector from path " + model.paramFile.getPath());
        }
        registerNativeCleanup(cleanupAction(ptr));

        logger.debug("Created detector for model " + model.paramFile.getName());
    }

    @Override
    protected List<NeuralNetworkPipeResult> detectNative(
            Mat letterboxed, double nmsThresh, double boxThresh) {
        var results = NcnnJNI.detect(ptr, letterboxed.getNativeObjAddr(), boxThresh, nmsThresh);
        if (results == null) {
            return List.of();
        }
        List<NeuralNetworkPipeResult> detections = new ArrayList<>(results.length);
        for (var detection : results) {
            if (detection == null || detection.rect == null) {
                return List.of();
            }
            detections.add(
                    new NeuralNetworkPipeResult(
                            detection.rect, detection.class_id, detection.conf));
        }
        return detections;
    }

    private static Runnable cleanupAction(long ptr) {
        return () -> NcnnJNI.destroy(ptr);
    }
}
