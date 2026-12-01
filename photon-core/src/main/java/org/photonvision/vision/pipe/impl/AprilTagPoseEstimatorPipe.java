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

import org.opencv.calib3d.Calib3d;
import org.opencv.core.MatOfPoint2f;
import org.opencv.core.Point;
import org.photonvision.vision.pipe.CVPipe;
import org.wpilib.vision.apriltag.AprilTagDetection;
import org.wpilib.vision.apriltag.AprilTagPoseEstimate;
import org.wpilib.vision.apriltag.AprilTagPoseEstimator;
import org.wpilib.vision.apriltag.AprilTagPoseEstimator.Config;

public class AprilTagPoseEstimatorPipe
        extends CVPipe<AprilTagDetection, AprilTagPoseEstimate, PoseEstimatorPipeParams> {
    private final AprilTagPoseEstimator m_poseEstimator =
            new AprilTagPoseEstimator(new AprilTagPoseEstimator.Config(0, 0, 0, 0, 0));

    public AprilTagPoseEstimatorPipe() {
        super();
    }

    MatOfPoint2f cornersMat = new MatOfPoint2f();

    @Override
    protected AprilTagPoseEstimate process(AprilTagDetection in) {
        // Save the corner points of our detection to an array
        Point[] corners = new Point[4];
        for (int i = 0; i < 4; i++) {
            corners[i] = new Point(in.getCornerX(i), in.getCornerY(i));
        }
        // And shove into our matofpoints
        cornersMat.fromArray(corners);

        // Probably overwrites what was in temp before. I hope
        Calib3d.undistortImagePoints(
                cornersMat,
                cornersMat,
                params.calibration().getCameraIntrinsicsMat(),
                params.calibration().getDistCoeffsMat());

        // Save out undistorted corners
        corners = cornersMat.toArray();

        // Apriltagdetection expects an array in form [x1 y1 x2 y2 ...]
        var fixedCorners = new double[8];
        for (int i = 0; i < 4; i++) {
            fixedCorners[i * 2] = corners[i].x;
            fixedCorners[i * 2 + 1] = corners[i].y;
        }

        // Create a new Detection with the fixed corners
        var corrected =
                new AprilTagDetection(
                        in.getFamily(),
                        in.getId(),
                        in.getHamming(),
                        in.getDecisionMargin(),
                        in.getHomography(),
                        in.getCenterX(),
                        in.getCenterY(),
                        fixedCorners);

        return m_poseEstimator.estimateOrthogonalIteration(corrected, params.numIterations());
    }

    @Override
    public void setParams(PoseEstimatorPipeParams newParams) {
        if (this.params == null
                || !this.params.calibration().equals(newParams.calibration())
                || this.params.tagWidth() != newParams.tagWidth()) {
            var cameraMatrix = newParams.calibration().getCameraIntrinsicsMat();
            m_poseEstimator.setConfig(
                    new Config(
                            newParams.tagWidth(),
                            cameraMatrix.get(0, 0)[0],
                            cameraMatrix.get(1, 1)[0],
                            cameraMatrix.get(0, 2)[0],
                            cameraMatrix.get(1, 2)[0]));
        }

        super.setParams(newParams);
    }

    @Override
    public void release() {
        cornersMat.release();
    }
}
