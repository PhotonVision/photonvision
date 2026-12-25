# 2D AprilTag Tuning / Tracking

## Tracking AprilTags

After completing installation, wiring, and networking, open the Web UI and select the **AprilTag** pipeline type in the top-right card. In the **AprilTag** tab, use **Algorithm** to choose **UMich** (the default), **NAPA**, or **ArUco**. You should see a screen similar to the one below.

```{image} images/apriltag.png
:align: center
```

You are now able to detect and track AprilTags in 2D (yaw, pitch, roll, etc.). In order to get 3D data from your AprilTags, please see {ref}`here. <docs/apriltag-pipelines/3D-tracking:3D Tracking>`

## Tuning AprilTags

The **Target family** setting applies to all algorithms. The other controls in the **AprilTag** tab depend on the selected algorithm.

```{image} images/apriltag-tune.png
:align: center
:scale: 45 %
```

### Target Family

Target families are defined by two numbers (before and after the h). The first number is the number of bits the tag is able to encode (which means more tags are available in the respective family) and the second is the hamming distance. Hamming distance describes the ability for error correction while identifying tag ids. A high hamming distance generally means that it will be easier for a tag to be identified even if there are errors. However, as hamming distance increases, the number of available tags decreases.

The 2026 FRC game will be using 36h11 tags, which can be found [here](https://github.com/AprilRobotics/apriltag-imgs/tree/2bc821edb4eb7b408d13c6a590d326d8a9ec98f3/tag36h11).

## UMich settings

### Decimate

Decimation (also known as down-sampling) is the process of reducing the sampling frequency of a signal (in our case, the image). Increasing decimate will lead to an increased detection rate while decreasing detection distance. We recommend keeping this at the default value.

### Blur

This controls the sigma of Gaussian blur for tag detection. In clearer terms, increasing blur will make the image blurrier, decreasing it will make it closer to the original image. We strongly recommend that you keep blur to a minimum (0) due to it's high performance intensity unless you have an extremely noisy image.

### Threads

Threads refers to the threads within your coprocessor's CPU. The theoretical maximum is device dependent, but we recommend that users to stick to one less than the amount of CPU threads that your coprocessor has. Increasing threads will increase performance at the cost of increased CPU load, temperature increase, etc. It may take some experimentation to find the most optimal value for your system.

### Refine Edges

The edges of the each polygon are adjusted to "snap to" high color differences surrounding it. It is recommended to use this in tandem with decimate as it can increase the quality of the initial estimate.

### Pose Iterations

Pose iterations controls how many iterations the UMich single-tag pose estimator runs. A smaller number between 0 and 100 is recommended. Fewer iterations can produce noisier poses when looking at the tag straight on, while more iterations can make the estimator settle more consistently on a potentially wrong pose. WPILib provides filters that can help with noisy tag readings.

### Max Error Bits

Max error bits, also known as hamming distance, is the number of positions at which corresponding pieces of data / tag are different. Put more generally, this is the number of bits (think of these as squares in the tag) that need to be changed / corrected in the tag to correctly detect it. A higher value means that more tags will be detected while a lower value cuts out tags that could be "questionable" in terms of detection.

We recommend a value of 0 for the 16h5 and at most 3 for the 36h11 family.

### Decision Margin Cutoff

The decision margin cutoff is how much “margin” the detector has left before it rejects a tag; increasing this rejects poorer tags. We recommend you keep this value around a 30.

## NAPA settings

NAPA uses the **Threads**, **Pose Iterations**, and **Decision Margin Cutoff** settings described above.

### Min Tag Size

Min Tag Size is the smallest tag side length, in pixels, that NAPA looks for. It is not a hard cutoff, so NAPA may still find some smaller tags. Lower values find farther tags but reduce FPS. NAPA uses this setting in steps, so small changes may have no effect. We recommend keeping the default and lowering it only if you need to see farther tags and have FPS to spare.

### Fit Tag Edges

Fit Tag Edges is a NAPA-only setting that refits each tag's corners to all of its outer and inner edges. It is experimental, off by default, and only works with 36h11 tags. It can improve corners on blurred or overexposed tags, but it reduces FPS, more so with many tags in view. Calibrate the camera at the resolution you are using before turning it on, because lens distortion can otherwise make corners worse.

## ArUco settings

ArUco uses adaptive threshold controls and optional corner refinement instead of the UMich settings above. Enable **Debug Threshold** to inspect the first thresholding step in the color stream. Enable **ArUco3** to trade some detection accuracy for speed.
