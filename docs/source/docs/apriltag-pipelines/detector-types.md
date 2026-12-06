# AprilTag Detection Algorithms

The AprilTag pipeline can detect AprilTag markers with the **UMich**, **NAPA**, or **ArUco** algorithm. Use the **Algorithm** dropdown in the **AprilTag** tab to switch between them without losing your settings.

## UMich

UMich uses the University of Michigan's [AprilTag](https://april.eecs.umich.edu/software/apriltag.html) library. It is the default and recommended for most use cases because it is more accurate than ArUco, though it typically runs at a lower frame rate.

## NAPA

NAPA is an AprilTag detector that's faster than UMich without needing decimation. It typically detects tags roughly 20× faster than UMich at Decimate 1, with little loss in range or corner accuracy: on FRC field images it found the same tags as UMich at Decimate 1. See the [NAPA repository](https://github.com/zwatx/NAPA) for the latest benchmarks.

## ArUco

ArUco uses [OpenCV's ArUco detector](https://docs.opencv.org/4.8.0/d9/d6a/group__aruco.html) with an AprilTag dictionary. It trades some accuracy for higher frame rates and lower latency, which can be useful on less powerful hardware.
