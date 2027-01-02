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
import org.photonvision.tflite.TFLiteJNI;
import org.photonvision.tflite.TFLiteJNI.TFLiteSource;
import org.photonvision.vision.pipe.impl.NeuralNetworkPipeResult;

/** Manages an object detector using the TFLite backend. */
public class TFLiteObjectDetector extends AbstractObjectDetector<TFLiteModel> {
    private static final Logger logger = new Logger(TFLiteObjectDetector.class, LogGroup.General);

    /** Pointer to the native object */
    private final long ptr;

    /**
     * Creates a new TFLite detector from the given model.
     *
     * @param model The model to create the detector from.
     * @param source The backend to run the detector on.
     */
    public TFLiteObjectDetector(TFLiteModel model, TFLiteSource backend) {
        super(model);
        try {
            ptr =
                    TFLiteJNI.create(
                            model.modelFile.getPath().toString(),
                            model.properties.version().ordinal(),
                            backend.value());
        } catch (Exception e) {
            logger.error("Failed to create detector from path " + model.modelFile.getPath(), e);
            throw new RuntimeException(
                    "Failed to create detector from path " + model.modelFile.getPath(), e);
        }

        if (ptr == 0) {
            logger.error(
                    "Failed to create detector from path "
                            + model.modelFile.getPath()
                            + ". Please ensure the model is valid and compatible with the TFLite backend.");
            throw new RuntimeException(
                    "Failed to create detector from path " + model.modelFile.getPath());
        }
        registerNativeCleanup(cleanupAction(ptr));
        if (!TFLiteJNI.isQuantized(ptr)) {
            throw new UnsupportedOperationException("Model must be quantized.");
        }

        logger.debug("Created detector for model " + model.modelFile.getName());
    }

    @Override
    protected List<NeuralNetworkPipeResult> detectNative(
            Mat letterboxed, double nmsThresh, double boxThresh) {
        var results = TFLiteJNI.detect(ptr, letterboxed.getNativeObjAddr(), boxThresh, nmsThresh);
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
        return () -> TFLiteJNI.destroy(ptr);
    }
}
