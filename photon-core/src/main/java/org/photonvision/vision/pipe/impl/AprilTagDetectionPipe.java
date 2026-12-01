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

import java.util.List;
import org.opencv.core.Mat;
import org.photonvision.vision.calibration.CameraCalibrationCoefficients;
import org.photonvision.vision.frame.Frame;
import org.photonvision.vision.pipe.CVPipe;
import org.photonvision.vision.pipeline.AprilTagPipelineSettings;
import org.wpilib.vision.apriltag.AprilTagDetection;
import org.wpilib.vision.apriltag.AprilTagPoseEstimate;

/** Detects AprilTags and provides the corresponding single-tag pose estimator. */
public abstract class AprilTagDetectionPipe<P> extends CVPipe<Frame, List<AprilTagDetection>, P> {
    public abstract void configure(AprilTagPipelineSettings settings);

    public abstract void configurePoseEstimator(
            AprilTagPipelineSettings settings,
            CameraCalibrationCoefficients calibration,
            double tagWidth);

    /** Returns the pose in EDN coordinates with the tag's Z axis pointing inward. */
    public abstract CVPipeResult<AprilTagPoseEstimate> estimatePose(AprilTagDetection detection);

    @Override
    protected final List<AprilTagDetection> process(Frame frame) {
        var image = frame.processedImage.getMat();
        return image.empty() ? List.of() : detect(image);
    }

    protected abstract List<AprilTagDetection> detect(Mat image);
}
