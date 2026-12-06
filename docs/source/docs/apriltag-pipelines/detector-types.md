# AprilTag Detection Algorithms

The AprilTag pipeline can detect AprilTag markers with the **UMich**, **NAPA**, or **ArUco** algorithm. Use the **Algorithm** dropdown in the **AprilTag** tab to switch between them without losing your settings.

## UMich

UMich uses the University of Michigan's [AprilTag](https://april.eecs.umich.edu/software/apriltag.html) library. It is the default and recommended for most use cases because it is more accurate than ArUco, though it typically runs at a lower frame rate.

## NAPA

NAPA uses the [NAPA](https://github.com/zwatx/NAPA) AprilTag detector, which is faster than UMich without needing decimation. On a Raspberry Pi 5 with 4 threads, finding the tags in 1280×720 field images took NAPA 0.6–1.1 ms, UMich 1.9–2.1 ms at Decimate 4 (which missed two of three tags in one image), and UMich about 20 ms at Decimate 1. **Min Tag Size** sets the smallest tag, in pixels across, it searches for; lower values find smaller, farther tags but take longer. NAPA uses the camera calibration, when there is one, to fit tag edges through the lens model. If NAPA's native library fails to load, the pipeline falls back to UMich and the tab shows an alert.

## ArUco

ArUco uses [OpenCV's ArUco detector](https://docs.opencv.org/4.8.0/d9/d6a/group__aruco.html) with an AprilTag dictionary. It trades some accuracy for higher frame rates and lower latency, which can be useful on less powerful hardware.
