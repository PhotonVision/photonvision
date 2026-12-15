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

import java.awt.Color;
import java.lang.ref.Cleaner;
import java.lang.ref.Cleaner.Cleanable;
import java.util.List;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.photonvision.common.logging.LogGroup;
import org.photonvision.common.logging.Logger;
import org.photonvision.common.util.ColorHelper;
import org.photonvision.ncnn.NcnnJNI;
import org.photonvision.ncnn.NcnnJNI.NcnnSource;
import org.photonvision.vision.pipe.impl.NeuralNetworkPipeResult;

/** Manages an object detector using the NCNN backend. */
public class NcnnObjectDetector implements ObjectDetector {
    private static final Logger logger = new Logger(NcnnObjectDetector.class, LogGroup.General);

    private static final Cleaner cleaner = Cleaner.create();

    private final Cleanable cleanable;

    private static Runnable cleanupAction(long ptr) {
        return () -> {
            NcnnJNI.destroy(ptr);
        };
    }

    /** Pointer to the native object */
    private final long ptr;

    private final NcnnModel model;

    private final Size inputSize;

    /** Returns the model in use by this detector. */
    @Override
    public NcnnModel getModel() {
        return model;
    }

    /**
     * Creates a new NCNN detector from the given model.
     *
     * @param model The model to create the detector from.
     */
    public NcnnObjectDetector(NcnnModel model) {
        int width = model.properties.resolutionWidth();
        int height = model.properties.resolutionHeight();

        if (width != height) {
            throw new RuntimeException(
                    "Failed to create detector - make sure width and height input dimension are equal!");
        }

        this.model = model;
        this.inputSize = new Size(width, height);

        try {
            ptr =
                    NcnnJNI.create(
                            model.binFile.getPath(),
                            model.paramFile.getPath(),
                            height,
                            model.properties.version().ordinal(),
                            NcnnSource.CPU.value());
        } catch (Exception e) {
            logger.error("Failed to create detector from path " + model.paramFile.getPath(), e);
            throw new RuntimeException(
                    "Failed to create detector from path " + model.paramFile.getPath(), e);
        }

        if (invalidPtr()) {
            logger.error(
                    "Failed to create detector from path "
                            + model.paramFile.getPath()
                            + ". Please ensure the model is valid and compatible with the NCNN backend.");
            throw new RuntimeException(
                    "Failed to create detector from path " + model.paramFile.getPath());
        }

        logger.debug("Created detector for model " + model.paramFile.getName());

        cleanable = cleaner.register(this, cleanupAction(ptr));
    }

    @Override
    public List<String> getClasses() {
        return model.properties.labels();
    }

    @Override
    public List<NeuralNetworkPipeResult> detect(Mat in, double nmsThresh, double boxThresh) {
        if (invalidPtr()) {
            logger.error(
                    "Detector is not initialized, and so it can't be used! Model: "
                            + model.paramFile.getName());
            return List.of();
        }

        Mat letterboxed = new Mat();
        Letterbox scale =
                Letterbox.letterbox(
                        in, letterboxed, this.inputSize, ColorHelper.colorToScalar(Color.GRAY));
        if (!letterboxed.size().equals(this.inputSize)) {
            letterboxed.release();
            throw new RuntimeException("Letterboxed frame is not the right size!");
        }

        var results = NcnnJNI.detect(ptr, letterboxed.getNativeObjAddr(), boxThresh, nmsThresh);

        letterboxed.release();

        if (results == null) {
            return List.of();
        }

        return scale.resizeDetections(
                List.of(results).stream()
                        .map(it -> new NeuralNetworkPipeResult(it.rect, it.class_id, it.conf))
                        .toList());
    }

    @Override
    public void release() {
        cleanable.clean();
    }

    private boolean invalidPtr() {
        return ptr == 0;
    }
}
