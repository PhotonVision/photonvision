# AprilTag Detection Algorithms

The AprilTag pipeline can detect AprilTag markers with the **UMich**, **NAPA**, or **ArUco** algorithm. Use the **Algorithm** dropdown in the **AprilTag** tab to switch between them without losing your settings.

## UMich

UMich uses the University of Michigan's [AprilTag](https://april.eecs.umich.edu/software/apriltag.html) library. It is the default and recommended for most use cases because it is more accurate than ArUco, though it typically runs at a lower frame rate.

## NAPA

NAPA is an AprilTag detector that is faster than UMich without needing decimation, with little loss in corner accuracy. It is useful when you need full resolution to see small or distant tags but UMich at Decimate 1 is too slow. If NAPA fails to load, pipelines set to it use UMich and show an alert. See the [NAPA repository](https://github.com/zwatx/NAPA) for the latest benchmarks.

## ArUco

ArUco uses [OpenCV's ArUco detector](https://docs.opencv.org/4.8.0/d9/d6a/group__aruco.html) with an AprilTag dictionary. It trades some accuracy for higher frame rates and lower latency, which can be useful on less powerful hardware.
