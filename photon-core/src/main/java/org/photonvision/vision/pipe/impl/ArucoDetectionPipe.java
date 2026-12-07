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
import org.opencv.core.MatOfPoint2f;
import org.opencv.core.Point;
import org.opencv.core.Size;
import org.opencv.core.TermCriteria;
import org.opencv.imgproc.Imgproc;
import org.opencv.objdetect.Objdetect;
import org.photonvision.vision.aruco.PhotonArucoDetector;
import org.photonvision.vision.frame.Frame;
import org.photonvision.vision.pipe.CVPipe;
import org.photonvision.vision.pipeline.AprilTagPipelineSettings;
import org.wpilib.vision.apriltag.AprilTagDetection;

public class ArucoDetectionPipe
        extends CVPipe<Frame, List<AprilTagDetection>, AprilTagPipelineSettings> {
    // ArucoDetector wrapper class
    private final PhotonArucoDetector photonDetector = new PhotonArucoDetector();

    // Ratio multiplied with image size and added to refinement window size
    private static final double kRefineWindowImageRatio = 0.004;
    // Ratio multiplied with max marker diagonal length and added to refinement window size
    private static final double kRefineWindowMarkerRatio = 0.03;

    // Detector configuration derived from the pipeline settings
    private ArucoDetectionPipeParams config;

    private final MatOfPoint2f cornersMat = new MatOfPoint2f();

    @Override
    protected List<AprilTagDetection> process(Frame frame) {
        // Draw the first thresholding step to the color image, outside detection timing.
        if (config.debugThreshold) {
            int windowSize = config.threshMinSize;
            if (windowSize % 2 == 0) windowSize++;
            Imgproc.adaptiveThreshold(
                    frame.processedImage.getMat(),
                    frame.colorImage.getMat(),
                    255,
                    Imgproc.ADAPTIVE_THRESH_MEAN_C,
                    Imgproc.THRESH_BINARY_INV,
                    windowSize,
                    config.threshConstant);
        }
        var imgMat = frame.processedImage.getMat();
        if (imgMat.empty()) return List.of();
        var detections = photonDetector.detect(imgMat);
        // manually do corner refinement ourselves
        if (config.useCornerRefinement) {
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
                                3, config.refinementMaxIterations, config.refinementMinErrorPx);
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
    public void setParams(AprilTagPipelineSettings settings) {
        var newConfig = new ArucoDetectionPipeParams();
        newConfig.tagFamily =
                switch (settings.tagFamily) {
                    case kTag36h11 -> Objdetect.DICT_APRILTAG_36h11;
                    case kTag16h5 -> Objdetect.DICT_APRILTAG_16h5;
                };

        newConfig.threshMinSize = Math.max(3, settings.threshWinSizes.getFirst());
        settings.threshWinSizes.setFirst(newConfig.threshMinSize);
        newConfig.threshStepSize = Math.max(2, settings.threshStepSize);
        settings.threshStepSize = newConfig.threshStepSize;
        newConfig.threshMaxSize =
                Math.max(newConfig.threshMinSize, settings.threshWinSizes.getSecond());
        settings.threshWinSizes.setSecond(newConfig.threshMaxSize);
        newConfig.threshConstant = settings.threshConstant;

        newConfig.useCornerRefinement = settings.useCornerRefinement;
        newConfig.refinementMaxIterations = settings.refineNumIterations;
        newConfig.refinementMinErrorPx = settings.refineMinErrorPx;
        newConfig.useAruco3 = settings.useAruco3;
        newConfig.aruco3MinMarkerSideRatio = settings.aruco3MinMarkerSideRatio;
        newConfig.aruco3MinCanonicalImgSide = settings.aruco3MinCanonicalImgSide;
        newConfig.debugThreshold = settings.debugThreshold;

        if (config == null || !config.equals(newConfig)) {
            photonDetector
                    .getDetector()
                    .setDictionary(Objdetect.getPredefinedDictionary(newConfig.tagFamily));
            var detectParams = photonDetector.getParams();

            detectParams.set_adaptiveThreshWinSizeMin(newConfig.threshMinSize);
            detectParams.set_adaptiveThreshWinSizeStep(newConfig.threshStepSize);
            detectParams.set_adaptiveThreshWinSizeMax(newConfig.threshMaxSize);
            detectParams.set_adaptiveThreshConstant(newConfig.threshConstant);

            detectParams.set_errorCorrectionRate(newConfig.errorCorrectionRate);

            detectParams.set_useAruco3Detection(newConfig.useAruco3);
            detectParams.set_minSideLengthCanonicalImg(newConfig.aruco3MinCanonicalImgSide);
            detectParams.set_minMarkerLengthRatioOriginalImg(
                    (float) newConfig.aruco3MinMarkerSideRatio);

            photonDetector.setParams(detectParams);
        }

        config = newConfig;
        super.setParams(settings);
    }

    public PhotonArucoDetector getPhotonDetector() {
        return photonDetector;
    }

    @Override
    public void release() {
        photonDetector.release();
        cornersMat.release();
    }
}
