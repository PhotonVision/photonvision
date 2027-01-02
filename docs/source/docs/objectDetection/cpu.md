# CPU Object Detection

## How it works

PhotonVision runs object detection on the CPU using [NCNN](https://github.com/Tencent/ncnn). This backend is available on 64-bit Linux, including x86_64 computers and ARM boards such as the Raspberry Pi.

## Supported models

PhotonVision currently ONLY supports Ultralytics YOLOv8 and YOLOv11 detection models exported to NCNN! Other models require different post-processing code and will NOT work.

The model input size is the `imgsz` used at export. When you upload the model, set width/height to that same size.

## Converting Custom Models

:::{important}
You must pass `imgsz` when exporting. If you are not sure what size to use, start with `320`.
:::

Export a PyTorch (`.pt`) checkpoint with Ultralytics. See the [Ultralytics NCNN export docs](https://docs.ultralytics.com/integrations/ncnn) for the full reference.

```bash
pip install ultralytics
yolo export model=your_model.pt format=ncnn imgsz=320
```

Or run the same export as a Python script:

```python
from ultralytics import YOLO

model = YOLO("your_model.pt")
model.export(format="ncnn", imgsz=320)
```

:::{note}
Quantization and precision are optional. `quantize=16` stores FP16 weights. In our testing, neither quantization nor a lower precision improved inference latency significantly. FP16 does make the model file smaller.
:::

Exporting generates a `*_ncnn_model/` directory containing `model.ncnn.param` and `model.ncnn.bin`. Upload both files via the **Object Detection** tab in **Settings**, and set the width and height to match the `imgsz` value used during export.

 **Note:** Both files must share the exact same base filename (differing only by their `.ncnn.param` and `.ncnn.bin` extensions).
 * **Valid:** `my_model.ncnn.param` and `my_model.ncnn.bin`
* **Invalid:** `model_1.ncnn.param` and `model_2.ncnn.bin`

Please ensure that the model you are attempting to convert is among the {ref}`supported models <docs/objectDetection/cpu:Supported Models>` and using the PyTorch format.
