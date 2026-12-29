/*
 * MIT License
 *
 * Copyright (c) PhotonVision
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package org.photonvision.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

public class VideoSimUtilTest {
    @Test
    public void testWireframe() {
        // Given a field with 3 subdivisions
        var lines = VideoSimUtil.getFieldFloorLines(3, 16.54175, 8.0137);

        // Then we draw lines at 1/3 and 2/3 of width/height
        double[][][] expectedLines = {
            {{-8.270875, -1.3356166666666668}, {8.270875, -1.3356166666666668}},
            {{-2.756958333333333, -4.00685}, {-2.756958333333333, 4.00685}},
            {{-8.270875, 1.3356166666666664}, {8.270875, 1.3356166666666664}},
            {{2.756958333333334, -4.00685}, {2.756958333333334, 4.00685}}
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
}
