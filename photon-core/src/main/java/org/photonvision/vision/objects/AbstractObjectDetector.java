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
import org.photonvision.vision.pipe.impl.NeuralNetworkPipeResult;

/** Shared preprocessing and postprocessing for native object detectors. */
public abstract class AbstractObjectDetector<TModel extends Model> implements ObjectDetector {
    private static final Cleaner cleaner = Cleaner.create();
    private static final Logger logger =
            new Logger(AbstractObjectDetector.class, LogGroup.General);

    protected final TModel model;
    protected final Size inputSize;
    protected final Mat letterboxed = new Mat();

    private Cleanable cleanable;
    private volatile boolean initialized;

    protected AbstractObjectDetector(TModel model) {
        this.model = model;
        this.inputSize =
                new Size(model.properties.resolutionWidth(), model.properties.resolutionHeight());
    }

    /** Registers backend cleanup without retaining this detector in the cleanup action. */
    protected final void registerNativeCleanup(Runnable cleanupAction) {
        cleanable = cleaner.register(this, cleanupAction);
        initialized = true;
    }

    @Override
    public TModel getModel() {
        return model;
    }

    @Override
    public List<String> getClasses() {
        return model.properties.labels();
    }

    @Override
    public final List<NeuralNetworkPipeResult> detect(Mat in, double nmsThresh, double boxThresh) {
        if (!isValid()) {
            logUninitialized();
            return List.of();
        }

        Letterbox scale =
                Letterbox.letterbox(
                        in, letterboxed, inputSize, ColorHelper.colorToScalar(Color.GRAY));
        if (!letterboxed.size().equals(inputSize)) {
            throw new RuntimeException("Letterboxed frame is not the right size!");
        }

        var detections = detectNative(letterboxed, nmsThresh, boxThresh);
        if (detections == null) {
            return List.of();
        }

        return scale.resizeDetections(detections);
    }

    protected boolean isValid() {
        return initialized;
    }

    protected void logUninitialized() {
        logger.error("Detector is not initialized! Model: " + model.getPath().getFileName());
    }

    protected abstract List<NeuralNetworkPipeResult> detectNative(
            Mat letterboxed, double nmsThresh, double boxThresh);

    @Override
    public void release() {
        initialized = false;
        if (cleanable != null) {
            cleanable.clean();
        }
        letterboxed.release();
    }
}
