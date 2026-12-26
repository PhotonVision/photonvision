# Filesystem Directory

PhotonVision stores and loads settings in the {code}`photonvision_config` directory, in the same folder as the PhotonVision JAR is stored. On supported hardware, this is in the {code}`/opt/photonvision` directory. The contents of this directory can be exported as a zip archive from the settings page of the interface, under "export settings". This export will contain everything detailed below. These settings can later be uploaded using "import settings", to restore configurations from previous backups.

## Directory Structure

The directory structure is outlined below.

```text
.
├── conf.d
│   ├── photon.json
│   └── photon.sqlite
├── image-metadata.json
├── photonvision_config
│   ├── calibration
│   │   └── 4be2943f-8366-48bb-9416-66157a19b941
│   │       └── imgs
│   │           ├── 1280x720
│   │           │   ├── img0.png
│   │           │   ├── img1.png
│   │           │   ├── img2.png
│   │           │   └── img3.png
│   │           └── 1280x800
│   │               ├── img0.png
│   │               ├── img1.png
│   │               ├── img2.png
│   │               └── img3.png
│   ├── imgSaves
|   │   ├── HP_Wide_Vision_HD_Camera_input_2026-12-13T010334255.jpg
|   │   ├── HP_Wide_Vision_HD_Camera_input_2026-12-13T010337518.jpg
|   │   └── HP_Wide_Vision_HD_Camera_input_2026-12-13T010338719.jpg
│   ├── logs
│   │   ├── photonvision-2026-08-16_21-00-26.log
│   │   ├── photonvision-2026-11-27_23-23-24.log
│   │   └── photonvision-2026-11-28_02-14-48.log
│   ├── models
│   │   ├── AGPL-LICENSE.txt
│   │   ├── fuelV1-yolo11n.rknn
│   │   └── yolov8nCOCO.rknn
│   └── photon.sqlite
└── photonvision.jar
```

- conf.d -- directory containing configuration defaults used to initialize the settings database
  - photon.sqlite -- if present, will be copied as the default database (it must be a valid photonvision database)
  - photon.json -- a JSON file used to populate values in the default database if photon.sqlite isn't present or isn't valid
- image-metadata.json -- information about the image (present on coprocessors that use a PhotonVision-provided image)
- photonvision_config -- directory containing current settings and saved data
  - calibration -- images saved from the last run of the calibration routine, organized by camera UID and resolution
  - imgSaves -- images saved with the input/output save commands
  - logs -- timestamped logs in the format {code}`photonvision-YYYY-MM-D_HH-MM-SS.log` (Note: timestamps will likely be significantly behind the real time because most coprocessors don't have real-time-clocks, but they will be monotonically increasing)
  - models -- object detection models
  - photon.sqlite -- the active database where settings are stored
- photonvision.jar -- the photonvision program

## Importing and Exporting Settings

The entire settings directory can be exported as a ZIP archive from the settings page.

```{raw} html
<video width="85%" controls>
    <source src="../../_static/assets/import-export-settings.mp4" type="video/mp4">
    Your browser does not support the video tag.
</video>
```

A variety of files can be imported back into PhotonVision:

- ZIP Archive ({code}`.zip`)
  - Useful for restoring a full configuration from a different PhotonVision instance.
- Single Config File
  - Currently-supported Files
    - {code}`hardwareConfig.json`
    - {code}`hardwareSettings.json`
    - {code}`networkSettings.json`
    - {code}`fieldLayout.json`
  - Useful for simple hardware or network configuration tasks without overwriting all settings.
