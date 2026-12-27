# Settings Defaults JSON Files

Default values for configuring a coprocessor can be defined in a {code}`photon.json` file which is used to initialize the settings database whenever a new one is created by PhotonVision, which happens when PhotonVision is run for the first time and after a "Factory Reset". This can be particularly useful for coprocessors that have built-in cameras, status LEDs, or other hardware requiring special configuration.

## File Location

The {code}`photon.json` file must be stored in the {code}`conf.d` directory under the root PhotonVision folder, which is typically {code}`/opt/photonvision`. If a {code}`photon.sqlite` file is also stored in this directory, it will take precedence and be tried first. If initializing the database using the sqlite file fails, then the JSON file will be used. If this also fails, an empty database will be created.

## Creating and modifying a photon.json file

### Using `pvdbx.py`

The easiest way to create a {code}`photon.json` file is using the {code}`pvdbx.py` program included in the PhotonVision repo {code}`scripts` directory to create the json file from an existing {code}`photon.sqlite` database. After creating the file copy it to the appropriate {code}`conf.d` directory and it's ready to go.

The program can be run with either:
```
python3 pvdbx.py {sqlite-to-export}
```

or

```
uv run pvdbx.py {sqlite-to-export}
```

The usage options are:

```
usage: pvdbx.py [-h] [-o OUTPUT_DIR] [-s] db

Convert a PhotonVision settings database into a formatted JSON representation that can be re-imported by PhotonVision.

positional arguments:
  db                    Path to the SQLite database to convert to JSON

options:
  -h, --help            show this help message and exit
  -o, --output-dir OUTPUT_DIR
                        Output directory for saving `photon.json` (default: print to stdout)
  -s, --include-schema  Include a JSON representation of the SQL table schema (default: false)
```

### Editing the file

:::{warning}
JSON has strict syntax and no tolerance for formatting mistakes, so it's best to use a syntax-aware editor and test with `jq` or an online validator.
:::

Items that can be left to their default value can be removed from the json file since they will be recreated when PhotonVision loads the settings database for the first time.

Items that don't have a default value must be specified exactly as the PhotonVision configuration objects expect or it could cause PhotonVision to crash. The best reference are the configuration objects themselves, which are located in the {code}`./photon-core/src/main/java/org/photonvision/common/configuration/` directory of the repo.

## File Schema

The {code}`photon.json` file must conform to the following schema:

```json
{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "title": "PhotonVision Default Settings Schema",
  "type": "object",
  "properties": {
    "user_version": {
      "type": "integer"
    },
    "tables": {
      "type": "array",
      "items": {
        "type": "object",
        "properties": {
          "table": {
            "description": "The name of the table, e.g., 'global'",
            "type": "string"
          },
          "rows": {
            "description": "The rows for this table, with each row object have the columns as the keys and the contents as the values",
            "type": "array",
            "items": {
              "type": "object"
            }
          }
        },
        "required": [
          "table",
          "rows"
        ]
      }
    }
  },
  "required": [
    "user_version",
    "tables"
  ]
}
```

- {code}`user_version` (required): The version of the settings database that the tables can be imported into.
    - This value is derived from the migration process (see DbMigration.java)
    - Do not change this value unless you update the entire file to match the appropriate database structure
    - A {code}`photon.json` file for any earlier verison of the database will be imported and migrated as long as that version is still supported.
- {code}`tables` (required): Defines the contents that will be imported into the database.
    - This is an array of objects where each one represents a table in the database
    - The {code}`table` key is the name of the table in the database
    - The {code}`rows` key holds and array of row objects that represent individual rows of that table
        - Each row object is an object with the key being the column and the value being the contents

## Example File

### Minimal Example
The JSON below is a minimal file containing only non-defualt parameters for the [Luma P2](https://luma.vision/products/luma-p2) camera. All other settings will be automatically set to their defaults when the database is loaded for the first time.

```json
{
  "user_version": 202705,
  "tables": [
    {
      "table": "global",
      "rows": [
        {
          "config_name": "hardwareConfig",
          "contents": {
            "deviceName": "Luma P2",
            "supportURL": "https://docs.luma.vision",
             "statusLEDConfig": {
               "type": "SPI",
               "spiBus": 0,
               "chipSelect": 0,
               "numLeds": 11,
               "brightness": 31
             },
            "vendorFOV": 110.0
          }
        },
        {
          "config_name": "networkConfig",
          "contents": {
            "networkManagerIface":  "eth0"
          }
        }
      ]
    },
    {
      "table": "cameras",
      "rows": [
        {
          "unique_name": "8258afd5-fc9e-4fb9-be6a-9076a9ef1765",
          "contents": {
            "uniqueName": "8258afd5-fc9e-4fb9-be6a-9076a9ef1765",
            "matchedCameraInfo": {
              "type": "PVCameraInfo.PVCSICameraInfo",
              "path": "/base/axi/pcie@1000120000/rp1/i2c@88000/ov9281@60",
              "uniquePath": "/base/axi/pcie@1000120000/rp1/i2c@88000/ov9281@60",
              "baseName": "OV9281"
            },
            "nickname": "OV9281",
            "deactivated": false,
            "cameraQuirks": {
              "baseName": "unicam",
              "usbVid": -1,
              "usbPid": -1,
              "displayName": "",
              "quirks": {
                "Gain": true,
                "LifeCamControls": false,
                "PsEyeControls": false,
                "FPSCap100": false,
                "AwbRedBlueGain": true,
                "CompletelyBroken": false,
                "AdjustableFocus": false,
                "StickyFPS": false,
                "ArduCamCamera": false,
                "ArduOV9281Controls": true,
                "ArduOV2311Controls": false,
                "ArduOV9782Controls": false,
                "InnoOV9281Controls": false,
                "ArduOV9782": false,
                "See3Cam_24CUG": false
              }
            },
            "FOV": 110.0,
            "pipelineSettings": [
              {
                "type": "AprilTagPipelineSettings",
                "pipelineIndex": 0,
                "streamingFrameDivisor": "QUARTER",
                "decimate": 2
              }
            ]
          }
        }
      ]
    }
  ]
}
```

### Complete Example
This is a complete example default configuration file for the [Luma P2](https://luma.vision/products/luma-p2) camera. It shows the contents of both the {code}`gloabl` and {code}`cameras` tables with the built-in CSI camera activated.

```json
{
  "user_version": 202705,
  "tables": [
    {
      "table": "global",
      "rows": [
        {
          "config_name": "hardwareSettings",
          "contents": {
            "ledBrightnessPercentage": 100
          }
        },
        {
          "config_name": "networkConfig",
          "contents": {
            "ntServerAddress": "0",
            "connectionType": 0,
            "staticIp": "",
            "hostname": "photonvision",
            "runNTServer": false,
            "shouldManage": true,
            "shouldPublishProto": false,
            "networkManagerIface": "eth0",
            "setStaticCommand": "nmcli con mod ${interface} ipv4.addresses ${ipaddr}/8 ipv4.method \"manual\" ipv6.method \"disabled\"",
            "setDHCPcommand": "nmcli con mod ${interface} ipv4.method \"auto\" ipv6.method \"disabled\""
          }
        },
        {
          "config_name": "hardwareConfig",
          "contents": {
            "deviceName": "Luma P2",
            "supportURL": "https://docs.luma.vision",
            "statusLEDConfig": {
              "type": "SPI",
              "spiBus": 0,
              "chipSelect": 0,
              "numLeds": 11,
              "brightness": 31
            },
            "vendorFOV": 110.0
          }
        },
        {
          "config_name": "neuralNetworkProperties",
          "contents": {
            "models": []
          }
        }
      ]
    },
    {
      "table": "cameras",
      "rows": [
        {
          "unique_name": "8258afd5-fc9e-4fb9-be6a-9076a9ef1765",
          "contents": {
            "uniqueName": "8258afd5-fc9e-4fb9-be6a-9076a9ef1765",
            "matchedCameraInfo": {
              "type": "PVCameraInfo.PVCSICameraInfo",
              "path": "/base/axi/pcie@1000120000/rp1/i2c@88000/ov9281@60",
              "uniquePath": "/base/axi/pcie@1000120000/rp1/i2c@88000/ov9281@60",
              "baseName": "OV9281"
            },
            "nickname": "OV9281",
            "deactivated": false,
            "cameraQuirks": {
              "baseName": "unicam",
              "usbVid": -1,
              "usbPid": -1,
              "displayName": "",
              "quirks": {
                "Gain": true,
                "LifeCamControls": false,
                "PsEyeControls": false,
                "FPSCap100": false,
                "AwbRedBlueGain": true,
                "CompletelyBroken": false,
                "AdjustableFocus": false,
                "StickyFPS": false,
                "ArduCamCamera": false,
                "ArduOV9281Controls": true,
                "ArduOV2311Controls": false,
                "ArduOV9782Controls": false,
                "InnoOV9281Controls": false,
                "ArduOV9782": false,
                "See3Cam_24CUG": false
              }
            },
            "FOV": 110.0,
            "calibrations": [],
            "currentPipelineIndex": 0,
            "streamIndex": 0,
            "pipelineSettings": [
              {
                "type": "AprilTagPipelineSettings",
                "pipelineIndex": 0,
                "pipelineType": "AprilTag",
                "inputImageRotationMode": "DEG_0",
                "pipelineNickname": "New Pipeline",
                "cameraAutoExposure": false,
                "cameraExposureRaw": 20.0,
                "cameraMinExposureRaw": 1.0,
                "cameraMaxExposureRaw": 100.0,
                "cameraBrightness": 50,
                "cameraGain": 75,
                "cameraRedGain": 11,
                "cameraBlueGain": 20,
                "cameraVideoModeIndex": 0,
                "streamingFrameDivisor": "QUARTER",
                "ledMode": false,
                "inputShouldShow": false,
                "outputShouldShow": true,
                "cameraAutoWhiteBalance": false,
                "cameraWhiteBalanceTemp": 4000.0,
                "blockForFrames": true,
                "hsvHue": {
                  "first": 50,
                  "second": 180
                },
                "hsvSaturation": {
                  "first": 50,
                  "second": 255
                },
                "hsvValue": {
                  "first": 50,
                  "second": 255
                },
                "hueInverted": false,
                "outputShouldDraw": true,
                "outputMaximumTargets": 20,
                "contourArea": {
                  "first": 0.0,
                  "second": 100.0
                },
                "contourRatio": {
                  "first": 0.0,
                  "second": 20.0
                },
                "contourFullness": {
                  "first": 0.0,
                  "second": 100.0
                },
                "contourSpecklePercentage": 5,
                "contourSortMode": "Largest",
                "contourTargetOffsetPointEdge": "Center",
                "contourTargetOrientation": "Landscape",
                "offsetRobotOffsetMode": "None",
                "offsetSinglePoint": {
                  "x": 0.0,
                  "y": 0.0
                },
                "offsetDualPointA": {
                  "x": 0.0,
                  "y": 0.0
                },
                "offsetDualPointAArea": 0.0,
                "offsetDualPointB": {
                  "x": 0.0,
                  "y": 0.0
                },
                "offsetDualPointBArea": 0.0,
                "contourGroupingMode": "Single",
                "contourIntersection": "Up",
                "solvePNPEnabled": false,
                "targetModel": "kAprilTag6p5in_36h11",
                "cornerDetectionStrategy": "APPROX_POLY_DP_AND_EXTREME_CORNERS",
                "cornerDetectionUseConvexHulls": true,
                "cornerDetectionExactSideCount": false,
                "cornerDetectionSideCount": 4,
                "cornerDetectionAccuracyPercentage": 10.0,
                "algorithm": "Umich",
                "tagFamily": "kTag36h11",
                "decimate": 2,
                "blur": 0.0,
                "threads": 4,
                "debug": false,
                "refineEdges": true,
                "numIterations": 40,
                "hammingDist": 0,
                "decisionMargin": 35,
                "doMultiTarget": false,
                "doSingleTargetAlways": false,
                "threshWinSizes": {
                  "first": 11,
                  "second": 91
                },
                "threshStepSize": 40,
                "threshConstant": 10.0,
                "debugThreshold": false,
                "useCornerRefinement": true,
                "refineNumIterations": 30,
                "refineMinErrorPx": 0.005,
                "useAruco3": false,
                "aruco3MinMarkerSideRatio": 0.02,
                "aruco3MinCanonicalImgSide": 32
              }
            ],
            "driveModeSettings": {
              "pipelineIndex": -1,
              "pipelineType": "DriverMode",
              "inputImageRotationMode": "DEG_0",
              "pipelineNickname": "Driver Mode",
              "cameraAutoExposure": true,
              "cameraExposureRaw": 20.0,
              "cameraMinExposureRaw": 1.0,
              "cameraMaxExposureRaw": 100.0,
              "cameraBrightness": 50,
              "cameraGain": 75,
              "cameraRedGain": 11,
              "cameraBlueGain": 20,
              "cameraVideoModeIndex": 0,
              "streamingFrameDivisor": "NONE",
              "ledMode": false,
              "inputShouldShow": true,
              "outputShouldShow": true,
              "cameraAutoWhiteBalance": false,
              "cameraWhiteBalanceTemp": 4000.0,
              "blockForFrames": true,
              "offsetPoint": {
                "first": 0.0,
                "second": 0.0
              },
              "crosshair": true
            }
          }
        }
      ]
    }
  ]
}
```
