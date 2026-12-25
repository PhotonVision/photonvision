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

package org.photonvision.vision.pipeline;

import java.util.Objects;
import org.photonvision.common.util.numbers.IntegerCouple;
import org.photonvision.vision.apriltag.AprilTagFamily;
import org.photonvision.vision.target.TargetModel;

public class AprilTagPipelineSettings extends AdvancedPipelineSettings {
    public FiducialAlgorithm algorithm = FiducialAlgorithm.Umich;
    public AprilTagFamily tagFamily = AprilTagFamily.kTag36h11;
    public int decimate = 1;
    public double blur = 0;
    public int threads = 4; // Multiple threads seems to be better performance on most platforms
    public boolean debug = false;
    public boolean refineEdges = true;
    public int numIterations = 40;
    public int hammingDist = 0;
    public int decisionMargin = 35;
    public boolean doMultiTarget = false;
    public boolean doSingleTargetAlways = false;

    // ArUco fields (used when algorithm == FiducialAlgorithm.Aruco)
    public IntegerCouple threshWinSizes = new IntegerCouple(11, 91);
    public int threshStepSize = 40;
    public double threshConstant = 10;
    public boolean debugThreshold = false;

    public boolean useCornerRefinement = true;
    public int refineNumIterations = 30;
    public double refineMinErrorPx = 0.005;

    public boolean useAruco3 = false;
    public double aruco3MinMarkerSideRatio = 0.02;
    public int aruco3MinCanonicalImgSide = 32;

    // NAPA fields (used when algorithm == FiducialAlgorithm.Napa)
    public int napaMinTagPx = 22;
    public boolean napaFitTagEdges = false;

    // 3d settings

    public AprilTagPipelineSettings() {
        super();
        pipelineType = PipelineType.AprilTag;
        targetModel = TargetModel.kAprilTag6p5in_36h11;
        cameraExposureRaw = 20;
        cameraAutoExposure = false;
        ledMode = false;
    }

    @Override
    public int hashCode() {
        final int prime = 31;
        int result = super.hashCode();
        result = prime * result + ((algorithm == null) ? 0 : algorithm.hashCode());
        result = prime * result + ((tagFamily == null) ? 0 : tagFamily.hashCode());
        result = prime * result + decimate;
        long temp;
        temp = Double.doubleToLongBits(blur);
        result = prime * result + (int) (temp ^ (temp >>> 32));
        result = prime * result + threads;
        result = prime * result + (debug ? 1231 : 1237);
        result = prime * result + (refineEdges ? 1231 : 1237);
        result = prime * result + numIterations;
        result = prime * result + hammingDist;
        result = prime * result + decisionMargin;
        result = prime * result + (doMultiTarget ? 1231 : 1237);
        result = prime * result + (doSingleTargetAlways ? 1231 : 1237);
        result = prime * result + Objects.hashCode(threshWinSizes);
        result = prime * result + threshStepSize;
        temp = Double.doubleToLongBits(threshConstant);
        result = prime * result + (int) (temp ^ (temp >>> 32));
        result = prime * result + (debugThreshold ? 1231 : 1237);
        result = prime * result + (useCornerRefinement ? 1231 : 1237);
        result = prime * result + refineNumIterations;
        temp = Double.doubleToLongBits(refineMinErrorPx);
        result = prime * result + (int) (temp ^ (temp >>> 32));
        result = prime * result + (useAruco3 ? 1231 : 1237);
        temp = Double.doubleToLongBits(aruco3MinMarkerSideRatio);
        result = prime * result + (int) (temp ^ (temp >>> 32));
        result = prime * result + aruco3MinCanonicalImgSide;
        result = prime * result + napaMinTagPx;
        result = prime * result + (napaFitTagEdges ? 1231 : 1237);
        return result;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!super.equals(obj)) return false;
        if (getClass() != obj.getClass()) return false;
        AprilTagPipelineSettings other = (AprilTagPipelineSettings) obj;
        if (algorithm != other.algorithm) return false;
        if (tagFamily != other.tagFamily) return false;
        if (decimate != other.decimate) return false;
        if (Double.doubleToLongBits(blur) != Double.doubleToLongBits(other.blur)) return false;
        if (threads != other.threads) return false;
        if (debug != other.debug) return false;
        if (refineEdges != other.refineEdges) return false;
        if (numIterations != other.numIterations) return false;
        if (hammingDist != other.hammingDist) return false;
        if (decisionMargin != other.decisionMargin) return false;
        if (doMultiTarget != other.doMultiTarget) return false;
        if (doSingleTargetAlways != other.doSingleTargetAlways) return false;
        if (threshWinSizes != null
                ? !threshWinSizes.equals(other.threshWinSizes)
                : other.threshWinSizes != null) return false;
        if (threshStepSize != other.threshStepSize) return false;
        if (Double.doubleToLongBits(threshConstant)
                != Double.doubleToLongBits(other.threshConstant)) return false;
        if (debugThreshold != other.debugThreshold) return false;
        if (useCornerRefinement != other.useCornerRefinement) return false;
        if (refineNumIterations != other.refineNumIterations) return false;
        if (Double.doubleToLongBits(refineMinErrorPx)
                != Double.doubleToLongBits(other.refineMinErrorPx)) return false;
        if (useAruco3 != other.useAruco3) return false;
        if (Double.doubleToLongBits(aruco3MinMarkerSideRatio)
                != Double.doubleToLongBits(other.aruco3MinMarkerSideRatio)) return false;
        if (aruco3MinCanonicalImgSide != other.aruco3MinCanonicalImgSide) return false;
        if (napaMinTagPx != other.napaMinTagPx) return false;
        if (napaFitTagEdges != other.napaFitTagEdges) return false;
        return true;
    }
}
