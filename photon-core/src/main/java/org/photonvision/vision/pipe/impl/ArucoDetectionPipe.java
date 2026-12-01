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
import org.opencv.core.MatOfPoint2f;
import org.opencv.core.Point;
import org.opencv.core.Size;
import org.opencv.core.TermCriteria;
import org.opencv.imgproc.Imgproc;
import org.opencv.objdetect.Objdetect;
import org.photonvision.common.util.math.MathUtils;
import org.photonvision.vision.aruco.PhotonArucoDetector;
import org.photonvision.vision.calibration.CameraCalibrationCoefficients;
import org.photonvision.vision.frame.Frame;
import org.photonvision.vision.pipe.impl.ArucoPoseEstimatorPipe.ArucoPoseEstimatorPipeParams;
import org.photonvision.vision.pipeline.AprilTagPipelineSettings;
import org.wpilib.vision.apriltag.AprilTagDetection;
import org.wpilib.vision.apriltag.AprilTagPoseEstimate;

public class ArucoDetectionPipe extends AprilTagDetectionPipe<ArucoDetectionPipeParams> {
    private final ArucoPoseEstimatorPipe poseEstimator = new ArucoPoseEstimatorPipe();
    // ArucoDetector wrapper class
    private final PhotonArucoDetector photonDetector = new PhotonArucoDetector();

    // Ratio multiplied with image size and added to refinement window size
    private static final double kRefineWindowImageRatio = 0.004;
    // Ratio multiplied with max marker diagonal length and added to refinement window size
    private static final double kRefineWindowMarkerRatio = 0.03;

    private final MatOfPoint2f cornersMat = new MatOfPoint2f();
    private boolean debugThreshold;

    @Override
    public void configure(AprilTagPipelineSettings settings) {
        var newParams = new ArucoDetectionPipeParams();
        newParams.tagFamily =
                switch (settings.tagFamily) {
                    case kTag36h11 -> Objdetect.DICT_APRILTAG_36h11;
                    case kTag16h5 -> Objdetect.DICT_APRILTAG_16h5;
                };

        newParams.threshMinSize = Math.max(3, settings.threshWinSizes.getFirst());
        settings.threshWinSizes.setFirst(newParams.threshMinSize);
        newParams.threshStepSize = Math.max(2, settings.threshStepSize);
        settings.threshStepSize = newParams.threshStepSize;
        newParams.threshMaxSize =
                Math.max(newParams.threshMinSize, settings.threshWinSizes.getSecond());
        settings.threshWinSizes.setSecond(newParams.threshMaxSize);
        newParams.threshConstant = settings.threshConstant;

        newParams.useCornerRefinement = settings.useCornerRefinement;
        newParams.refinementMaxIterations = settings.refineNumIterations;
        newParams.refinementMinErrorPx = settings.refineMinErrorPx;
        newParams.useAruco3 = settings.useAruco3;
        newParams.aruco3MinMarkerSideRatio = settings.aruco3MinMarkerSideRatio;
        newParams.aruco3MinCanonicalImgSide = settings.aruco3MinCanonicalImgSide;
        setParams(newParams);
        debugThreshold = settings.debugThreshold;
    }

    @Override
    public void configurePoseEstimator(
            AprilTagPipelineSettings settings,
            CameraCalibrationCoefficients calibration,
            double tagWidth) {
        poseEstimator.setParams(new ArucoPoseEstimatorPipeParams(calibration, tagWidth));
    }

    @Override
    public CVPipeResult<AprilTagPoseEstimate> estimatePose(AprilTagDetection detection) {
        var result = poseEstimator.run(detection);
        var pose = result.output;
        // The estimator returns OpenCV poses. Convert to the AprilTag convention so
        // TrackedTarget's inverse conversion restores the original poses.
        result.output =
                new AprilTagPoseEstimate(
                        MathUtils.convertApriltagtoOpenCV(pose.pose1),
                        MathUtils.convertApriltagtoOpenCV(pose.pose2),
                        pose.error1,
                        pose.error2);
        return result;
    }

    @Override
    public CVPipeResult<List<AprilTagDetection>> run(Frame frame) {
        // Draw the first thresholding step to the color image, outside detection timing.
        if (debugThreshold) {
            int windowSize = params.threshMinSize;
            if (windowSize % 2 == 0) windowSize++;
            Imgproc.adaptiveThreshold(
                    frame.processedImage.getMat(),
                    frame.colorImage.getMat(),
                    255,
                    Imgproc.ADAPTIVE_THRESH_MEAN_C,
                    Imgproc.THRESH_BINARY_INV,
                    windowSize,
                    params.threshConstant);
        }
        return super.run(frame);
    }

    @Override
    protected List<AprilTagDetection> detect(Mat imgMat) {
        var detections = photonDetector.detect(imgMat);
        // manually do corner refinement ourselves
        if (params.useCornerRefinement) {
            for (int detIdx = 0; detIdx < detections.length; detIdx++) {
                var detection = detections[detIdx];
                double[] xCorners = new double[4];
                double[] yCorners = new double[4];
                for (int i = 0; i < 4; i++) {
                    xCorners[i] = detection.getCornerX(i);
                    yCorners[i] = detection.getCornerY(i);
                }
                Point[] cornerPoints = {
                    new Point(xCorners[0], yCorners[0]),
                    new Point(xCorners[1], yCorners[1]),
                    new Point(xCorners[2], yCorners[2]),
                    new Point(xCorners[3], yCorners[3])
                };
                double bltr =
                        Math.hypot(
                                cornerPoints[2].x - cornerPoints[0].x,
                                cornerPoints[2].y - cornerPoints[0].y);
                double brtl =
                        Math.hypot(
                                cornerPoints[3].x - cornerPoints[1].x,
                                cornerPoints[3].y - cornerPoints[1].y);
                double minDiag = Math.min(bltr, brtl);
                int halfWindowLength =
                        (int)
                                Math.ceil(
                                        kRefineWindowImageRatio
                                                * Math.min(imgMat.rows(), imgMat.cols()));
                halfWindowLength += (int) (minDiag * kRefineWindowMarkerRatio);
                // dont do refinement on small markers
                if (halfWindowLength < 4) continue;
                var halfWindowSize = new Size(halfWindowLength, halfWindowLength);
                cornersMat.fromArray(cornerPoints);
                var criteria =
                        new TermCriteria(
                                3, params.refinementMaxIterations, params.refinementMinErrorPx);
                Imgproc.cornerSubPix(
                        imgMat, cornersMat, halfWindowSize, new Size(-1, -1), criteria);
                cornerPoints = cornersMat.toArray();
                for (int i = 0; i < cornerPoints.length; i++) {
                    var pt = cornerPoints[i];
                    xCorners[i] = pt.x;
                    yCorners[i] = pt.y;
                }
                // Update the detection's corners in place
                double[] corners = new double[8];
                for (int i = 0; i < 4; i++) {
                    corners[i * 2] = xCorners[i];
                    corners[i * 2 + 1] = yCorners[i];
                }
                var updated =
                        new AprilTagDetection(
                                detection.getFamily(),
                                detection.getId(),
                                detection.getHamming(),
                                detection.getDecisionMargin(),
                                detection.getHomography(),
                                (xCorners[0] + xCorners[1] + xCorners[2] + xCorners[3]) / 4.0,
                                (yCorners[0] + yCorners[1] + yCorners[2] + yCorners[3]) / 4.0,
                                corners);
                detections[detIdx] = updated;
            }
        }
        return List.of(detections);
    }

    @Override
    public void setParams(ArucoDetectionPipeParams newParams) {
        if (this.params == null || !this.params.equals(newParams)) {
            System.out.println("Changing tag family to " + newParams.tagFamily);
            photonDetector
                    .getDetector()
                    .setDictionary(Objdetect.getPredefinedDictionary(newParams.tagFamily));
            var detectParams = photonDetector.getParams();

            detectParams.set_adaptiveThreshWinSizeMin(newParams.threshMinSize);
            detectParams.set_adaptiveThreshWinSizeStep(newParams.threshStepSize);
            detectParams.set_adaptiveThreshWinSizeMax(newParams.threshMaxSize);
            detectParams.set_adaptiveThreshConstant(newParams.threshConstant);

            detectParams.set_errorCorrectionRate(newParams.errorCorrectionRate);

            detectParams.set_useAruco3Detection(newParams.useAruco3);
            detectParams.set_minSideLengthCanonicalImg(newParams.aruco3MinCanonicalImgSide);
            detectParams.set_minMarkerLengthRatioOriginalImg(
                    (float) newParams.aruco3MinMarkerSideRatio);

            photonDetector.setParams(detectParams);
        }

        super.setParams(newParams);
    }

    public PhotonArucoDetector getPhotonDetector() {
        return photonDetector;
    }

    @Override
    public void release() {
        photonDetector.release();
        cornersMat.release();
        poseEstimator.release();
    }
}
