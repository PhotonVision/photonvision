# AprilTag Detection Algorithms

The AprilTag pipeline can detect AprilTag markers with either the **UMich** or **ArUco** algorithm. Use the **Algorithm** dropdown in the **AprilTag** tab to switch between them without losing your settings.

## UMich

UMich uses the University of Michigan's [AprilTag](https://april.eecs.umich.edu/software/apriltag.html) library. It is the default and recommended for most use cases because it is more accurate than ArUco, though it typically runs at a lower frame rate.

## ArUco

ArUco uses [OpenCV's ArUco detector](https://docs.opencv.org/4.8.0/d9/d6a/group__aruco.html) with an AprilTag dictionary. It trades some accuracy for higher frame rates and lower latency, which can be useful on less powerful hardware.
