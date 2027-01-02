# Controlling LEDs

You can control the vision LEDs of supported hardware via PhotonLib using `setLED()`/`SetLEDMode()`/`setLEDMode()` (Java, C++, and Python respectively) on a `PhotonCamera` instance. The modes are provided by the `VisionLEDMode` enum in Java and Python, and by `photon::LEDMode` in C++. These values include `kOff`, `kOn`, `kBlink`, and `kDefault`. `kDefault` uses the default LED value from the selected pipeline.

```{eval-rst}
.. tab-set-code::
   .. code-block:: java

      // Blink the LEDs.
      camera.setLED(VisionLEDMode.kBlink);

   .. code-block:: c++

      // Blink the LEDs.
      camera.SetLEDMode(photon::LEDMode::kBlink);

   .. code-block:: python

      # Blink the LEDs.
      from photonlibpy.photon_camera import VisionLEDMode

      camera.setLEDMode(VisionLEDMode.kBlink)
```
