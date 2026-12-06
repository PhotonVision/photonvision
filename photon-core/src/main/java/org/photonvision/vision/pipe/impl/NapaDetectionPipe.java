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

package org.photonvision.vision.pipe.impl;

import java.util.ArrayList;
import java.util.List;
import org.photonvision.vision.apriltag.NapaTagDetector;
import org.photonvision.vision.frame.Frame;
import org.photonvision.vision.pipe.CVPipe;
import org.photonvision.vision.pipeline.AprilTagPipelineSettings;
import org.wpilib.vision.apriltag.AprilTagDetection;

/** NAPA detection with AprilTag-compatible corners and quality filtering. */
public class NapaDetectionPipe
        extends CVPipe<Frame, List<AprilTagDetection>, AprilTagPipelineSettings> {
    private NapaTagDetector detector;

    @Override
    public void setParams(AprilTagPipelineSettings settings) {
        String family = settings.tagFamily.getNativeName();
        if (detector == null || !detector.getFamily().equals(family)) {
            // Allocate first so a failed allocation leaves the previous detector usable.
            var created = new NapaTagDetector(family);
            release();
            detector = created;
        }
        detector.setThreads(settings.threads);
        super.setParams(settings);
    }

    @Override
    protected List<AprilTagDetection> process(Frame frame) {
        var image = frame.processedImage.getMat();
        if (image.empty()) return List.of();
        detector.setCalibration(frame.frameStaticProperties.cameraCalibration);
        var detections = detector.detect(image, params.napaMinTagPx);
        var accepted = new ArrayList<AprilTagDetection>(detections.size());
        for (var detection : detections) {
            if (detection.getDecisionMargin() < params.decisionMargin) continue;
            if (detection.getHamming() > params.hammingDist) continue;
            accepted.add(detection);
        }
        return accepted;
    }

    /**
     * Close native workers and buffers; setParams recreates them when this pipe is selected again.
     */
    @Override
    public void release() {
        if (detector != null) {
            detector.close();
            detector = null;
        }
    }
}
