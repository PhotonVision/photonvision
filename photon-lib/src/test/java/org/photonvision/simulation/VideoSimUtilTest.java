package org.photonvision.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.awt.GraphicsEnvironment;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.Scalar;
import org.opencv.highgui.HighGui;
import org.photonvision.estimation.RotTrlTransform3d;
import org.photonvision.jni.CombinedRuntimeLoader;
import org.wpilib.math.geometry.Pose3d;
import org.wpilib.math.geometry.Rotation3d;

public class VideoSimUtilTest {
    @Test
    public void testWireframe() {
        // Given a field with 3 subdivisions
        var lines = VideoSimUtil.getFieldFloorLines(3, 16.54175, 8.0137);

        double[][][] expectedLines = {
            {{0.0, 2.6712333333333333}, {16.54175, 2.6712333333333333}},
            {{5.513916666666667, 0.0}, {5.513916666666667, 8.0137}},
            {{0.0, 5.342466666666667}, {16.54175, 5.342466666666667}},
            {{11.027833333333334, 0.0}, {11.027833333333334, 8.0137}},
            {{0.0, 8.0137}, {16.54175, 8.0137}},
            {{16.54175, 0.0}, {16.54175, 8.0137}}
        };

        for (var line : lines) {
            for (int i = 0; i < line.size() - 1; i++) {
                var point1 = line.get(i);
                var point2 = line.get(i + 1);
                System.out.println(
                        "segment(("
                                + point1.getX()
                                + ", "
                                + point1.getY()
                                + "), ("
                                + point2.getX()
                                + ", "
                                + point2.getY()
                                + "))");
            }
            System.out.println();
        }

        assertEquals(expectedLines.length, lines.size(), "Field line count changed");
        for (int i = 0; i < expectedLines.length; i++) {
            var line = lines.get(i);
            assertEquals(2, line.size(), "Point count changed for field line " + i);

            for (int j = 0; j < 2; j++) {
                assertEquals(
                        expectedLines[i][j][0],
                        line.get(j).getX(),
                        1e-12,
                        "X coordinate changed for field line " + i + " point " + j);
                assertEquals(
                        expectedLines[i][j][1],
                        line.get(j).getY(),
                        1e-12,
                        "Y coordinate changed for field line " + i + " point " + j);
            }
        }
    }

    @Test
    public void testRenderAndDisplayFieldWireframe() throws IOException {
        assumeFalse(GraphicsEnvironment.isHeadless(), "HighGui requires a display");
        CombinedRuntimeLoader.loadLibraries(VideoSimUtilTest.class, Core.NATIVE_LIBRARY_NAME);

        var prop = new SimCameraProperties();
        var cameraPose = new Pose3d(-6.5, 0, 1.4, new Rotation3d(0, Math.toRadians(10), 0));
        var camRt = RotTrlTransform3d.makeRelativeTo(cameraPose);
        var destination = Mat.zeros(prop.getResHeight(), prop.getResWidth(), CvType.CV_8UC3);

        try {
            VideoSimUtil.drawFieldWireframe(
                    camRt,
                    prop,
                    0.02,
                    2,
                    new Scalar(255, 255, 255),
                    3,
                    1,
                    new Scalar(0, 180, 255),
                    destination,
                    16.54175,
                    8.0137,
                    new Pose3d());

            HighGui.imshow("Simulated field wireframe", destination);
            HighGui.waitKey(30000);
        } finally {
            HighGui.destroyAllWindows();
            destination.release();
        }
    }
}
