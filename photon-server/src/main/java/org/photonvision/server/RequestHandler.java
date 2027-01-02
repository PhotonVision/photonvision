/*
 * Copyright (C) Photon Vision.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.photonvision.server;

import io.avaje.json.JsonException;
import io.avaje.jsonb.Json;
import io.avaje.jsonb.Types;
import io.javalin.http.Context;
import io.javalin.http.UploadedFile;
import java.io.*;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.opencv.core.MatOfByte;
import org.opencv.core.MatOfInt;
import org.opencv.core.Point3;
import org.opencv.core.Size;
import org.opencv.imgcodecs.Imgcodecs;
import org.photonvision.common.configuration.ConfigProvider;
import org.photonvision.common.configuration.NetworkConfig;
import org.photonvision.common.configuration.NeuralNetworkModelManager;
import org.photonvision.common.configuration.NeuralNetworkModelsSettings.ModelProperties;
import org.photonvision.common.dataflow.DataChangeDestination;
import org.photonvision.common.dataflow.DataChangeService;
import org.photonvision.common.dataflow.events.IncomingWebSocketEvent;
import org.photonvision.common.dataflow.events.OutgoingUIEvent;
import org.photonvision.common.dataflow.networktables.NetworkTablesManager;
import org.photonvision.common.dataflow.websocket.UIPhotonConfiguration;
import org.photonvision.common.hardware.HardwareManager;
import org.photonvision.common.hardware.Platform;
import org.photonvision.common.logging.LogGroup;
import org.photonvision.common.logging.Logger;
import org.photonvision.common.networking.NetworkManager;
import org.photonvision.common.util.ShellExec;
import org.photonvision.common.util.TimedTaskManager;
import org.photonvision.common.util.file.ProgramDirectoryUtilities;
import org.photonvision.tflite.TFLiteJNI.TFLiteSource;
import org.photonvision.vision.calibration.CameraCalibrationCoefficients;
import org.photonvision.vision.camera.CameraQuirk;
import org.photonvision.vision.camera.PVCameraInfo;
import org.photonvision.vision.objects.NcnnModel;
import org.photonvision.vision.objects.ObjectDetector;
import org.photonvision.vision.objects.RknnModel;
import org.photonvision.vision.objects.TFLiteModel;
import org.photonvision.vision.processes.VisionSourceManager;
import org.zeroturnaround.zip.ZipUtil;

public class RequestHandler {
    // Treat all 2XX calls as "INFO"
    // Treat all 4XX calls as "ERROR"
    // Treat all 5XX calls as "ERROR"

    private static final Logger logger = new Logger(RequestHandler.class, LogGroup.WebServer);

    private static boolean testMode = false;

    public static void onStatusRequest(Context ctx) {
        ctx.status(200);
        ctx.result("not dead yet");
    }

    public static void setTestMode(boolean isTestMode) {
        testMode = isTestMode;
    }

    @Json
    record CommonCameraUniqueName(String cameraUniqueName) {}

    @Json
    record ImageSnapshot(String snapshotName, String cameraUniqueName, byte[] snapshotData) {}

    @Json
    record ImageSnapshotsResponse(List<ImageSnapshot> snapshots) {}

    public static void onSettingsImportRequest(Context ctx) {
        var file = ctx.uploadedFile("data");

        if (file == null) {
            ctx.status(400);
            ctx.result(
                    "No File was sent with the request. Make sure that the settings zip is sent at the key 'data'");
            logger.error(
                    "No File was sent with the request. Make sure that the settings zip is sent at the key 'data'");
            return;
        }

        if (!file.extension().contains("zip")) {
            ctx.status(400);
            ctx.result(
                    "The uploaded file was not of type 'zip'. The uploaded file should be a .zip file.");
            logger.error(
                    "The uploaded file was not of type 'zip'. The uploaded file should be a .zip file.");
            return;
        }

        // Create a temp file
        var tempFilePath = handleTempFileCreation(file);

        if (tempFilePath.isEmpty()) {
            ctx.status(500);
            ctx.result("There was an error while creating a temporary copy of the file");
            logger.error("There was an error while creating a temporary copy of the file");
            return;
        }

        // Importing deletes the current config, so check this before touching anything
        if (!ZipUtil.containsEntry(tempFilePath.get(), "photon.sqlite")) {
            ctx.status(400);
            ctx.result("The uploaded zip is not a settings export (no photon.sqlite found)");
            logger.error("The uploaded zip is not a settings export (no photon.sqlite found)");
            return;
        }

        ConfigProvider.getInstance().setWriteTaskEnabled(false);
        ConfigProvider.getInstance().disableFlushOnShutdown();
        // We want to delete the -whole- zip file, so we need to teardown loggers for now
        logger.info("Writing new settings zip (logs may be truncated)...");
        Logger.closeAllLoggers();
        if (ConfigProvider.saveUploadedSettingsZip(tempFilePath.get())) {
            ctx.status(200);
            ctx.result("Successfully saved the uploaded settings zip, rebooting...");
            restartProgram();
        } else {
            ctx.status(500);
            ctx.result("There was an error while saving the uploaded zip file");
        }
    }

    public static void onSettingsExportRequest(Context ctx) {
        logger.info("Exporting Settings to ZIP Archive");

        try {
            var zip = ConfigProvider.getInstance().getSettingsFolderAsZip();
            var stream = new FileInputStream(zip);
            logger.info("Uploading settings with size " + stream.available());

            ctx.contentType("application/zip");
            ctx.header(
                    "Content-Disposition",
                    "attachment; filename=\"photonvision-settings-export.zip\"");

            ctx.result(stream);
            ctx.status(200);
        } catch (IOException e) {
            logger.error("Unable to export settings archive, bad recode from zip to byte");
            ctx.status(500);
            ctx.result("There was an error while exporting the settings archive");
        }
    }

    public static void onHardwareConfigRequest(Context ctx) {
        var file = ctx.uploadedFile("data");

        if (file == null) {
            ctx.status(400);
            ctx.result(
                    "No File was sent with the request. Make sure that the hardware config json is sent at the key 'data'");
            logger.error(
                    "No File was sent with the request. Make sure that the hardware config json is sent at the key 'data'");
            return;
        }

        if (!file.extension().contains("json")) {
            ctx.status(400);
            ctx.result(
                    "The uploaded file was not of type 'json'. The uploaded file should be a .json file.");
            logger.error(
                    "The uploaded file was not of type 'json'. The uploaded file should be a .json file.");
            return;
        }

        // Create a temp file
        var tempFilePath = handleTempFileCreation(file);

        if (tempFilePath.isEmpty()) {
            ctx.status(500);
            ctx.result("There was an error while creating a temporary copy of the file");
            logger.error("There was an error while creating a temporary copy of the file");
            return;
        }

        if (ConfigProvider.getInstance().saveUploadedHardwareConfig(tempFilePath.get().toPath())) {
            ctx.status(200);
            ctx.result("Successfully saved the uploaded hardware config, rebooting...");
            logger.info("Successfully saved the uploaded hardware config, rebooting...");
            restartProgram();
        } else {
            ctx.status(500);
            ctx.result("There was an error while saving the uploaded hardware config");
            logger.error("There was an error while saving the uploaded hardware config");
        }
    }

    public static void onHardwareSettingsRequest(Context ctx) {
        var file = ctx.uploadedFile("data");

        if (file == null) {
            ctx.status(400);
            ctx.result(
                    "No File was sent with the request. Make sure that the hardware settings json is sent at the key 'data'");
            logger.error(
                    "No File was sent with the request. Make sure that the hardware settings json is sent at the key 'data'");
            return;
        }

        if (!file.extension().contains("json")) {
            ctx.status(400);
            ctx.result(
                    "The uploaded file was not of type 'json'. The uploaded file should be a .json file.");
            logger.error(
                    "The uploaded file was not of type 'json'. The uploaded file should be a .json file.");
            return;
        }

        // Create a temp file
        var tempFilePath = handleTempFileCreation(file);

        if (tempFilePath.isEmpty()) {
            ctx.status(500);
            ctx.result("There was an error while creating a temporary copy of the file");
            logger.error("There was an error while creating a temporary copy of the file");
            return;
        }

        if (ConfigProvider.getInstance()
                .saveUploadedHardwareSettings(tempFilePath.get().toPath())) {
            ctx.status(200);
            ctx.result("Successfully saved the uploaded hardware settings, rebooting...");
            logger.info("Successfully saved the uploaded hardware settings, rebooting...");
            restartProgram();
        } else {
            ctx.status(500);
            ctx.result("There was an error while saving the uploaded hardware settings");
            logger.error("There was an error while saving the uploaded hardware settings");
        }
    }

    public static void onNetworkConfigRequest(Context ctx) {
        var file = ctx.uploadedFile("data");

        if (file == null) {
            ctx.status(400);
            ctx.result(
                    "No File was sent with the request. Make sure that the network config json is sent at the key 'data'");
            logger.error(
                    "No File was sent with the request. Make sure that the network config json is sent at the key 'data'");
            return;
        }

        if (!file.extension().contains("json")) {
            ctx.status(400);
            ctx.result(
                    "The uploaded file was not of type 'json'. The uploaded file should be a .json file.");
            logger.error(
                    "The uploaded file was not of type 'json'. The uploaded file should be a .json file.");
            return;
        }

        // Create a temp file
        var tempFilePath = handleTempFileCreation(file);

        if (tempFilePath.isEmpty()) {
            ctx.status(500);
            ctx.result("There was an error while creating a temporary copy of the file");
            logger.error("There was an error while creating a temporary copy of the file");
            return;
        }

        if (ConfigProvider.getInstance().saveUploadedNetworkConfig(tempFilePath.get().toPath())) {
            ctx.status(200);
            ctx.result("Successfully saved the uploaded network config, rebooting...");
            logger.info("Successfully saved the uploaded network config, rebooting...");
            restartProgram();
        } else {
            ctx.status(500);
            ctx.result("There was an error while saving the uploaded network config");
            logger.error("There was an error while saving the uploaded network config");
        }
    }

    public static void onFieldLayoutRequest(Context ctx) {
        var file = ctx.uploadedFile("data");

        if (file == null) {
            ctx.status(400);
            ctx.result(
                    "No File was sent with the request. Make sure that the field layout json is sent at the key 'data'");
            logger.error(
                    "No File was sent with the request. Make sure that the field layout json is sent at the key 'data'");
            return;
        }

        if (!file.extension().contains("json")) {
            ctx.status(400);
            ctx.result(
                    "The uploaded file was not of type 'json'. The uploaded file should be a .json file.");
            logger.error(
                    "The uploaded file was not of type 'json'. The uploaded file should be a .json file.");
            return;
        }

        boolean saved;
        try {
            String contents;
            try (var reader =
                    new InputStreamReader(file.content(), StandardCharsets.UTF_8.newDecoder())) {
                contents = IOUtils.toString(reader);
            }
            saved = ConfigProvider.getInstance().saveUploadedFieldLayout(contents);
        } catch (CharacterCodingException | JsonException e) {
            ctx.status(400);
            ctx.result(
                    "Invalid field layout JSON. Use a WPILib Field layout with \"field-dimensions\" and, if present, \"field-tags\".");
            logger.error("Invalid uploaded field layout", e);
            return;
        } catch (IOException e) {
            ctx.status(500);
            ctx.result("There was an error while reading the uploaded field layout");
            logger.error("There was an error while reading the uploaded field layout", e);
            return;
        }

        if (saved) {
            ctx.status(200);
            ctx.result("Successfully saved the uploaded FieldLayout, rebooting...");
            logger.info("Successfully saved the uploaded FieldLayout, rebooting...");
            restartProgram();
        } else {
            ctx.status(500);
            ctx.result("There was an error while saving the uploaded FieldLayout");
            logger.error("There was an error while saving the uploaded FieldLayout");
        }
    }

    public static void onOfflineUpdateRequest(Context ctx) {
        var file = ctx.uploadedFile("jarData");

        if (file == null) {
            ctx.status(400);
            ctx.result(
                    "No File was sent with the request. Make sure that the new jar is sent at the key 'jarData'");
            logger.error(
                    "No File was sent with the request. Make sure that the new jar is sent at the key 'jarData'");
            return;
        }

        if (!file.extension().contains("jar")) {
            ctx.status(400);
            ctx.result(
                    "The uploaded file was not of type 'jar'. The uploaded file should be a .jar file.");
            logger.error(
                    "The uploaded file was not of type 'jar'. The uploaded file should be a .jar file.");
            return;
        }

        Path targetPath =
                Paths.get(ProgramDirectoryUtilities.getProgramDirectory(), "photonvision.jar");
        try (InputStream fileSteam = file.content()) {
            Files.copy(fileSteam, targetPath, StandardCopyOption.REPLACE_EXISTING);

            ctx.status(200);
            ctx.result(
                    "Offline update successfully complete. PhotonVision will restart in the background.");
            logger.info(
                    "Offline update successfully complete. PhotonVision will restart in the background.");
            restartProgram();
        } catch (FileNotFoundException e) {
            ctx.result("The current program jar file couldn't be found.");
            ctx.status(500);
            logger.error("The current program jar file couldn't be found.", e);
        } catch (IOException e) {
            ctx.result("Unable to overwrite the existing program with the new program.");
            ctx.status(500);
            logger.error("Unable to overwrite the existing program with the new program.", e);
        }
    }

    public static void onGeneralSettingsRequest(Context ctx) {
        NetworkConfig config;
        try {
            config = ctx.bodyAsClass(NetworkConfig.class);

            ctx.status(200);
            ctx.result("Successfully saved general settings");
            logger.info("Successfully saved general settings");
        } catch (IllegalStateException | JsonException e) {
            // If the settings can't be parsed, use the default network settings
            config = new NetworkConfig();

            ctx.status(400);
            ctx.result("The provided general settings were malformed");
            logger.error("The provided general settings were malformed", e);
        }

        ConfigProvider.getInstance().setNetworkSettings(config);
        ConfigProvider.getInstance().requestSave();

        NetworkManager.getInstance().reinitialize();

        NetworkTablesManager.getInstance().setConfig(config);
    }

    @Json
    record CameraSettingsRequest(
            double fov, Map<CameraQuirk, Boolean> quirksToChange, String cameraUniqueName) {}

    public static void onCameraSettingsRequest(Context ctx) {
        try {
            CameraSettingsRequest request = ctx.bodyAsClass(CameraSettingsRequest.class);
            // Extract the settings from the request
            double fov = request.fov;
            Map<CameraQuirk, Boolean> quirksToChange = request.quirksToChange;
            String cameraUniqueName = request.cameraUniqueName;

            if (cameraUniqueName == null || cameraUniqueName.isEmpty()) {
                ctx.status(400).result("cameraUniqueName is required");
                logger.error("cameraUniqueName is missing in the request");
                return;
            }

            logger.info("Changing camera FOV to: " + fov);

            logger.info("Changing quirks to: " + quirksToChange.toString());

            var module = VisionSourceManager.getInstance().vmm.getModule(cameraUniqueName);

            module.setFov(fov);
            module.changeCameraQuirks(quirksToChange);
            module.saveModule();

            ctx.status(200).result("Camera settings updated successfully");
        } catch (Exception e) {
            logger.error("Failed to process camera settings request", e);
            ctx.status(500).result("Failed to process camera settings request");
        }
    }

    public static void onLogExportRequest(Context ctx) {
        if (!Platform.isLinux()) {
            ctx.status(405);
            ctx.result("Logs can only be exported on a Linux platform");
            // INFO only log because this isn't ERROR worthy
            logger.info("Logs can only be exported on a Linux platform");
            return;
        }

        try {
            ShellExec shell = new ShellExec();
            var tempPath = Files.createTempFile("photonvision-journalctl", ".txt");
            var tempPath2 = Files.createTempFile("photonvision-kernelogs", ".txt");
            // In the command below:
            // dmesg = output all kernel logs since current boot
            // cat /var/log/kern.log = output all kernel logs since first boot
            shell.executeBashCommand(
                    "journalctl -a --output cat -u photonvision.service | sed -E 's/\\x1B\\[(0|30|31|32|33|34|35|36|37)m//g' >"
                            + tempPath.toAbsolutePath()
                            + " && dmesg > "
                            + tempPath2.toAbsolutePath());

            while (!shell.isOutputCompleted()) {
                // TODO: add timeout
            }

            if (shell.getExitCode() == 0) {
                // Wrote to the temp file! Zip and yeet it to the client

                var out = Files.createTempFile("photonvision-logs", "zip").toFile();

                try {
                    ZipUtil.packEntries(new File[] {tempPath.toFile(), tempPath2.toFile()}, out);
                } catch (Exception e) {
                    e.printStackTrace();
                }

                var stream = new FileInputStream(out);
                ctx.contentType("application/zip");
                ctx.header("Content-Disposition", "attachment; filename=\"photonvision-logs.zip\"");
                ctx.result(stream);
                ctx.status(200);
                logger.info("Outputting log ZIP with size " + stream.available());
            } else {
                ctx.status(500);
                ctx.result("The journalctl service was unable to export logs");
                logger.error("The journalctl service was unable to export logs");
            }
        } catch (IOException e) {
            ctx.status(500);
            ctx.result("There was an error while exporting journalctl logs");
            logger.error("There was an error while exporting journalctl logs", e);
        }
    }

    public static void onCalibrationCommitRequest(Context ctx) {
        logger.info("Calibrating camera! This will take a long time...");

        try {
            CommonCameraUniqueName request = ctx.bodyAsClass(CommonCameraUniqueName.class);

            var module = VisionSourceManager.getInstance().vmm.getModule(request.cameraUniqueName);
            if (module == null) {
                ctx.status(404);
                ctx.result(
                        "No vision module was found with cameraUniqueName ("
                                + request.cameraUniqueName
                                + ")");
                return;
            }

            var calData = module.commitCalibration();
            if (calData == null) {
                ctx.result("The calibration process failed");
                ctx.status(500);
                logger.error(
                        "The calibration process failed. Calibration data for module at cameraUniqueName ("
                                + request.cameraUniqueName
                                + ") was null");
                return;
            }

            ctx.result("Camera calibration successfully completed!");
            ctx.status(200);
            logger.info("Camera calibration successfully completed!");
        } catch (IllegalStateException | JsonException e) {
            ctx.status(400);
            ctx.result(
                    "The 'cameraUniqueName' field was not found in the request, or the camera is not in calibration mode. Please make sure the cameraUniqueName of the vision module is specified with the 'cameraUniqueName' key.");
            logger.error(
                    "The 'cameraUniqueName' field was not found in the request, or the camera is not in calibration mode.",
                    e);
        } catch (Exception e) {
            ctx.status(500);
            ctx.result("There was an error while committing the calibration");
            logger.error("There was an error while committing the calibration", e);
        }
    }

    public static void onCalibrationCancelRequest(Context ctx) {
        try {
            CommonCameraUniqueName request = ctx.bodyAsClass(CommonCameraUniqueName.class);

            var module = VisionSourceManager.getInstance().vmm.getModule(request.cameraUniqueName);
            if (module == null) {
                ctx.status(404);
                ctx.result(
                        "No vision module was found with cameraUniqueName ("
                                + request.cameraUniqueName
                                + ")");
                return;
            }

            module.cancelCalibration();

            ctx.result("The calibration process was canceled");
            ctx.status(200);
            logger.info(
                    "Calibration canceled for module at cameraUniqueName ("
                            + request.cameraUniqueName
                            + ")");
        } catch (JsonException e) {
            ctx.status(400);
            ctx.result("The provided calibration data was malformed.");
            logger.error("The provided calibration data was malformed.", e);
        } catch (Exception e) {
            ctx.status(500);
            ctx.result("There was an error while canceling the calibration");
            logger.error("There was an error while canceling the calibration", e);
        }
    }

    public static void onCalibrationComputeRequest(Context ctx) {
        try {
            CommonCameraUniqueName request = ctx.bodyAsClass(CommonCameraUniqueName.class);

            var module = VisionSourceManager.getInstance().vmm.getModule(request.cameraUniqueName);
            if (module == null) {
                ctx.status(404);
                ctx.result(
                        "No vision module was found with cameraUniqueName ("
                                + request.cameraUniqueName
                                + ")");
                return;
            }

            var calData = module.computeCalibration();
            if (calData == null) {
                ctx.status(500);
                ctx.result("The calibration computation failed");
                logger.error(
                        "The calibration computation failed for module at cameraUniqueName ("
                                + request.cameraUniqueName
                                + ")");
                return;
            }

            ctx.contentType("application/json");
            // Send the UI variant without observations -- the client fetches the full pending
            // calibration on demand (see onCalibrationJsonRequest) to draw them
            ctx.json(calData.cloneWithoutObservations());
            ctx.status(200);
            logger.info("Computed calibration for camera " + request.cameraUniqueName);
        } catch (IllegalStateException | JsonException e) {
            ctx.status(400);
            ctx.result("The provided calibration data was malformed.");
            logger.error("The provided calibration data was malformed.", e);
        } catch (Exception e) {
            ctx.status(500);
            ctx.result("There was an error while computing the calibration");
            logger.error("There was an error while computing the calibration", e);
        }
    }

    @Json
    record DataCalibrationImportRequest(
            String cameraUniqueName, CameraCalibrationCoefficients calibration) {}

    public static void onDataCalibrationImportRequest(Context ctx) {
        try {
            DataCalibrationImportRequest request =
                    ctx.bodyAsClass(DataCalibrationImportRequest.class);

            // A negative focal length is physically impossible, so reject the calibration
            var intrinsics =
                    request.calibration != null && request.calibration.cameraIntrinsics != null
                            ? request.calibration.cameraIntrinsics.data
                            : null;
            if (intrinsics == null
                    || intrinsics.length < 5
                    || intrinsics[0] < 0
                    || intrinsics[4] < 0) {
                ctx.status(400);
                ctx.result(
                        "The provided calibration data was malformed: invalid camera intrinsics");
                logger.error(
                        "Rejected calibration import with invalid intrinsics (fx="
                                + (intrinsics != null && intrinsics.length > 0
                                        ? intrinsics[0]
                                        : "n/a")
                                + ", fy="
                                + (intrinsics != null && intrinsics.length > 4
                                        ? intrinsics[4]
                                        : "n/a")
                                + ")");
                return;
            }

            var uploadCalibrationEvent =
                    new IncomingWebSocketEvent<>(
                            DataChangeDestination.DCD_ACTIVEMODULE,
                            "calibrationUploaded",
                            request.calibration,
                            request.cameraUniqueName,
                            null);
            DataChangeService.getInstance().publishEvent(uploadCalibrationEvent);

            ctx.status(200);
            ctx.result("Calibration imported successfully from imported data!");
            logger.info("Calibration imported successfully from imported data!");
        } catch (IllegalStateException | JsonException e) {
            ctx.status(400);
            ctx.result("The provided calibration data was malformed");
            logger.error("The provided calibration data was malformed", e);

        } catch (Exception e) {
            ctx.status(500);
            ctx.result("An error occurred while uploading calibration data");
            logger.error("An error occurred while uploading calibration data", e);
        }
    }

    public static void onProgramRestartRequest(Context ctx) {
        // TODO, check if this was successful or not
        ctx.status(204);
        restartProgram();
    }

    public static void onImportObjectDetectionModelRequest(Context ctx) {
        try {
            // Retrieve the uploaded files. NCNN also requires modelBinFile.
            var modelFile = ctx.uploadedFile("modelFile");
            var modelBinFile = ctx.uploadedFile("modelBinFile");

            // Strip any whitespaces on either side of the commas
            LinkedList<String> labels = new LinkedList<>();
            String rawLabels = ctx.formParam("labels");
            if (rawLabels != null) {
                for (String label : rawLabels.split(",")) {
                    labels.add(label.trim());
                }
            }
            int width = Integer.parseInt(ctx.formParam("width"));
            int height = Integer.parseInt(ctx.formParam("height"));
            NeuralNetworkModelManager.Version version =
                    switch (ctx.formParam("version").toString()) {
                        case "YOLOv5" -> NeuralNetworkModelManager.Version.YOLOV5;
                        case "YOLOv8" -> NeuralNetworkModelManager.Version.YOLOV8;
                        case "YOLO11" -> NeuralNetworkModelManager.Version.YOLOV11;
                        // Add more versions as necessary for new models
                        default -> {
                            ctx.status(400);
                            ctx.result("The provided version was not valid");
                            logger.error("The provided version was not valid");
                            yield null;
                        }
                    };

            if (modelFile == null) {
                ctx.status(400);
                ctx.result(
                        "No File was sent with the request. Make sure that the model file is sent at the key 'modelFile'");
                logger.error(
                        "No File was sent with the request. Make sure that the model file is sent at the key 'modelFile'");
                return;
            }

            if (labels == null || labels.isEmpty()) {
                ctx.status(400);
                ctx.result("The provided labels were malformed");
                logger.error("The provided labels were malformed");
                return;
            }

            if (width < 0
                    || height < 0
                    || width != Math.floor(width)
                    || height != Math.floor(height)) {
                ctx.status(400);
                ctx.result(
                        "The provided width and height were malformed. They must be integers greater than one.");
                logger.error(
                        "The provided width and height were malformed.  They must be integers greater than one.");
                return;
            }

            var supportedBackends = NeuralNetworkModelManager.getInstance().getSupportedBackends();
            if (supportedBackends.isEmpty()) {
                ctx.status(400);
                ctx.result("The current platform does not support object detection models");
                logger.error("The current platform does not support object detection models");
                return;
            }

            String uploadedName = modelFile.filename();

            logger.error("Uploaded file name: " + uploadedName);

            // changed to avoid duplicating logic in NeuralNetworkManager.java
            Optional<NeuralNetworkModelManager.Family> familyOpt =
                    NeuralNetworkModelManager.getInstance()
                            .findBackendSatisfying(f -> uploadedName.endsWith(f.extension()));

            if (familyOpt.isEmpty()) {
                ctx.status(400);
                ctx.result(
                        "The uploaded file type is not supported on this platform. Supported backends: "
                                + String.join(", ", supportedBackends));
                logger.error(
                        "Unsupported model upload '"
                                + uploadedName
                                + "' for backends "
                                + supportedBackends);
                return;
            }

            NeuralNetworkModelManager.Family family = familyOpt.get();

            if (family == NeuralNetworkModelManager.Family.NCNN) {
                if (modelBinFile == null) {
                    ctx.status(400);
                    ctx.result(
                            "NCNN models require both files. Upload the .ncnn.bin file at the key 'modelBinFile'");
                    logger.error("NCNN bin file was not provided");
                    return;
                }
                if (!modelBinFile.filename().endsWith(NcnnModel.BIN_EXTENSION)) {
                    ctx.status(400);
                    ctx.result(
                            "NCNN models must upload a file ending with '"
                                    + NcnnModel.BIN_EXTENSION
                                    + "' as modelBinFile");
                    logger.error(
                            "NCNN bin upload missing required suffix: " + modelBinFile.filename());
                    return;
                }

                String binName = modelBinFile.filename();

                String paramBase =
                        uploadedName.substring(
                                0, uploadedName.length() - NcnnModel.PARAM_EXTENSION.length());
                String binBase =
                        binName.substring(0, binName.length() - NcnnModel.BIN_EXTENSION.length());

                if (!paramBase.equals(binBase)) {
                    ctx.status(400);
                    ctx.result(
                            "NCNN .ncnn.param and .ncnn.bin files must share the same basename (e.g. model.ncnn.param and model.ncnn.bin)");
                    logger.error(
                            "NCNN upload basename mismatch: "
                                    + modelFile.filename()
                                    + " / "
                                    + modelBinFile.filename());
                    return;
                }
            }

            Path modelsDirectory = ConfigProvider.getInstance().getModelsDirectory().toPath();
            Path modelPath = modelsDirectory.resolve(modelFile.filename());
            Path binPath =
                    family == NeuralNetworkModelManager.Family.NCNN
                            ? modelsDirectory.resolve(modelBinFile.filename())
                            : null;

            if (modelPath.toFile().exists() || (binPath != null && binPath.toFile().exists())) {
                ctx.status(400);
                ctx.result(
                        "The model file already exists. Please delete the existing model file before uploading a new one.");
                logger.error(
                        "The model file already exists. Please delete the existing model file before uploading a new one.");
                return;
            }

            try (InputStream modelFileStream = modelFile.content()) {
                Files.copy(modelFileStream, modelPath, StandardCopyOption.REPLACE_EXISTING);
            }
            if (binPath != null) {
                try (InputStream binFileStream = modelBinFile.content()) {
                    Files.copy(binFileStream, binPath, StandardCopyOption.REPLACE_EXISTING);
                }
            }

            int idx = modelFile.filename().lastIndexOf('.');
            String nickname = modelFile.filename().substring(0, idx);

            ModelProperties modelProperties =
                    new ModelProperties(
                            modelPath, nickname, labels, width, height, family, version);

            if (!testMode) {
                ObjectDetector objDetector = null;

                try {
                    objDetector =
                            switch (family) {
                                case RUBIK ->
                                        new TFLiteModel(modelProperties, TFLiteSource.RUBIK).load();
                                case RKNN -> new RknnModel(modelProperties).load();
                                case NCNN -> new NcnnModel(modelProperties).load();
                            };
                } catch (RuntimeException e) {
                    ctx.status(400);
                    ctx.result("Failed to load object detection model: " + e.getMessage());

                    try {
                        Files.deleteIfExists(modelPath);
                        if (binPath != null) {
                            Files.deleteIfExists(binPath);
                        }
                    } catch (IOException ex) {
                        e.addSuppressed(ex);
                    }

                    logger.error("Failed to load object detection model", e);
                    return;
                } finally {
                    if (objDetector != null) {
                        objDetector.release();
                    }
                }
            }
            ConfigProvider.getInstance()
                    .getConfig()
                    .getNeuralNetworkProperties()
                    .addModelProperties(modelProperties);

            logger.debug(
                    ConfigProvider.getInstance()
                            .getConfig()
                            .getNeuralNetworkProperties()
                            .toString());

            NeuralNetworkModelManager.getInstance().discoverModels();

            ctx.status(200).result("Successfully uploaded object detection model");
        } catch (Exception e) {
            ctx.status(500).result("Error processing files: " + e.getMessage());
            logger.error("Error processing new object detection model", e);
        }

        DataChangeService.getInstance()
                .publishEvent(
                        new OutgoingUIEvent<>(
                                "fullsettings",
                                UIPhotonConfiguration.programStateToUi(
                                        ConfigProvider.getInstance().getConfig())));
    }

    public static void onExportObjectDetectionModelsRequest(Context ctx) {
        logger.info("Exporting Object Detection Models to ZIP Archive");

        try {
            var zip = ConfigProvider.getInstance().getObjectDetectionExportAsZip();
            var stream = new FileInputStream(zip);
            logger.info("Uploading object detection models with size " + stream.available());

            ctx.contentType("application/zip");
            ctx.header(
                    "Content-Disposition",
                    "attachment; filename=\"photonvision-object-detection-models-export.zip\"");

            ctx.result(stream);
            ctx.status(200);
        } catch (IOException e) {
            logger.error(
                    "Unable to export object detection models archive, bad recode from zip to byte");
            ctx.status(500);
            ctx.result("There was an error while exporting the object detection models archive");
        }
    }

    public static void onExportIndividualObjectDetectionModelRequest(Context ctx) {
        logger.info("Exporting Individual Object Detection Model");

        try {
            String modelPath = ctx.queryParam("modelPath");

            if (modelPath == null || modelPath.isEmpty()) {
                ctx.status(400);
                ctx.result("The provided model path was malformed");
                logger.error("The provided model path was malformed");
                return;
            }

            File modelFile = NeuralNetworkModelManager.getInstance().exportSingleModel(modelPath);

            var stream = new FileInputStream(modelFile);
            logger.info("Uploading object detection model with size " + stream.available());

            ctx.contentType("application/octet-stream");
            ctx.header("Content-Disposition", "attachment; filename=" + modelFile.getName());

            ctx.result(stream);
            ctx.status(200);
        } catch (IOException e) {
            logger.error("Unable to export object detection model, " + e);
            ctx.status(500);
            ctx.result("There was an error while exporting the object detection model");
        }
    }

    public static void onBulkImportObjectDetectionModelRequest(Context ctx) {
        var file = ctx.uploadedFile("data");

        if (file == null) {
            ctx.status(400);
            ctx.result(
                    "No File was sent with the request. Make sure that the object detection zip is sent at the key 'data'");
            logger.error(
                    "No File was sent with the request. Make sure that the object detection zip file is sent at the key 'data'");
            return;
        }

        if (!file.extension().contains("zip")) {
            ctx.status(400);
            ctx.result(
                    "The uploaded file was not of type 'zip'. The uploaded file should be a .zip file.");
            logger.error(
                    "The uploaded file was not of type 'zip'. The uploaded file should be a .zip file.");
            return;
        }

        // Create a temp file
        var tempFilePath = handleTempFileCreation(file);

        if (tempFilePath.isEmpty()) {
            ctx.status(500);
            ctx.result("There was an error while creating a temporary copy of the file");
            logger.error("There was an error while creating a temporary copy of the file");
            return;
        }

        Path tempDir = null;
        // Extract .rknn files from zip and move to models directory
        try {
            tempDir = Files.createTempDirectory("photonvision-od-models");
            ZipUtil.unpack(tempFilePath.get(), tempDir.toFile());

            Path targetModelsDir = ConfigProvider.getInstance().getModelsDirectory().toPath();

            // Copy all files from the source models directory to the target models directory
            try (var stream = Files.list(tempDir)) {
                for (Path modelFile : stream.toList()) {
                    if (Files.isRegularFile(modelFile)
                            && !modelFile.getFileName().toString().endsWith(".json")) {
                        logger.debug("Copying model file: " + modelFile.getFileName());
                        Files.copy(
                                modelFile,
                                Path.of(
                                        targetModelsDir.toString(),
                                        modelFile.getFileName().toString()),
                                StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
            logger.info("Successfully copied models from " + tempDir + " to " + targetModelsDir);

        } catch (Exception e) {
            ctx.status(500);
            ctx.result(
                    "There was an error while extracting and coyping the object detection models");
            logger.error(
                    "There was an error while extracting and copying the object detection models",
                    e);
            return;
        }

        if (ConfigProvider.getInstance()
                .saveUploadedNeuralNetworkProperties(
                        Path.of(tempDir.toString(), "photonvision-object-detection-models.json"))) {
            ctx.status(200);
            ctx.result("Successfully saved the uploaded object detection models, rebooting...");
            logger.info("Successfully saved the uploaded object detection models, rebooting...");
            restartProgram();
        } else {
            ctx.status(500);
            ctx.result("There was an error while saving the uploaded object detection models");
            logger.error("There was an error while saving the uploaded object detection models");
        }

        DataChangeService.getInstance()
                .publishEvent(
                        new OutgoingUIEvent<>(
                                "fullsettings",
                                UIPhotonConfiguration.programStateToUi(
                                        ConfigProvider.getInstance().getConfig())));
    }

    @Json
    record DeleteObjectDetectionModelRequest(Path modelPath) {}

    public static void onDeleteObjectDetectionModelRequest(Context ctx) {
        logger.info("Deleting object detection model");

        try {
            DeleteObjectDetectionModelRequest request =
                    ctx.bodyAsClass(DeleteObjectDetectionModelRequest.class);

            if (request.modelPath == null) {
                ctx.status(400);
                ctx.result("The provided model path was malformed");
                logger.error("The provided model path was malformed");
                return;
            }

            if (!request.modelPath.toFile().exists()) {
                ctx.status(400);
                ctx.result("The provided model path does not exist");
                logger.error("The provided model path does not exist");
                return;
            }

            Path pairedBinPath = null;
            if (request.modelPath.toString().endsWith(NcnnModel.PARAM_EXTENSION)) {
                pairedBinPath = NcnnModel.pairedBinPath(request.modelPath);
            }

            if (!request.modelPath.toFile().delete()) {
                ctx.status(500);
                ctx.result("Unable to delete the model file");
                logger.error("Unable to delete the model file");
                return;
            }

            if (pairedBinPath != null && pairedBinPath.toFile().exists()) {
                if (!pairedBinPath.toFile().delete()) {
                    ctx.status(500);
                    ctx.result("Unable to delete the paired NCNN .ncnn.bin file");
                    logger.error("Unable to delete the paired NCNN bin file: " + pairedBinPath);
                    return;
                }
            }

            if (!ConfigProvider.getInstance()
                    .getConfig()
                    .getNeuralNetworkProperties()
                    .removeModel(request.modelPath)) {
                ctx.status(400);
                ctx.result("The model's information was not found in the config");
                logger.error("The model's information was not found in the config");
                return;
            }

            NeuralNetworkModelManager.getInstance().discoverModels();

            ctx.status(200).result("Successfully deleted object detection model");

            DataChangeService.getInstance()
                    .publishEvent(
                            new OutgoingUIEvent<>(
                                    "fullsettings",
                                    UIPhotonConfiguration.programStateToUi(
                                            ConfigProvider.getInstance().getConfig())));

        } catch (Exception e) {
            ctx.status(500);
            ctx.result("Error deleting object detection model: " + e.getMessage());
            logger.error("Error deleting object detection model", e);
        }
    }

    @Json
    record RenameObjectDetectionModelRequest(Path modelPath, String newName) {}

    public static void onRenameObjectDetectionModelRequest(Context ctx) {
        try {
            RenameObjectDetectionModelRequest request =
                    ctx.bodyAsClass(RenameObjectDetectionModelRequest.class);

            if (request.modelPath == null) {
                ctx.status(400);
                ctx.result("The provided model path was malformed");
                logger.error("The provided model path was malformed");
                return;
            }

            if (!request.modelPath.toFile().exists()) {
                ctx.status(400);
                ctx.result("The provided model path does not exist");
                logger.error("The model path: " + request.modelPath + " does not exist");
                return;
            }

            if (request.newName == null || request.newName.isEmpty()) {
                ctx.status(400);
                ctx.result("The provided new name was malformed");
                logger.error("The provided new name was malformed");
                return;
            }

            if (!ConfigProvider.getInstance()
                    .getConfig()
                    .getNeuralNetworkProperties()
                    .renameModel(request.modelPath, request.newName)) {
                ctx.status(400);
                ctx.result("The model's information was not found in the config");
                logger.error("The model's information was not found in the config");
                return;
            }

            NeuralNetworkModelManager.getInstance().discoverModels();
            ctx.status(200).result("Successfully renamed object detection model");

            DataChangeService.getInstance()
                    .publishEvent(
                            new OutgoingUIEvent<>(
                                    "fullsettings",
                                    UIPhotonConfiguration.programStateToUi(
                                            ConfigProvider.getInstance().getConfig())));
        } catch (Exception e) {
            ctx.status(500);
            ctx.result("Error renaming object detection model: " + e.getMessage());
            logger.error("Error renaming object detection model", e);
            return;
        }
    }

    public static void onNukeObjectDetectionModelsRequest(Context ctx) {
        logger.info("Attempting to clear object detection models");
        try {
            NeuralNetworkModelManager.getInstance().clearModels();
            NeuralNetworkModelManager.getInstance().extractModels();
            ctx.status(200).result("Successfully cleared and reset object detection models");
        } catch (Exception e) {
            ctx.status(500);
            ctx.result("Error clearing object detection models: " + e.getMessage());
            logger.error("Error clearing object detection models", e);
        }

        DataChangeService.getInstance()
                .publishEvent(
                        new OutgoingUIEvent<>(
                                "fullsettings",
                                UIPhotonConfiguration.programStateToUi(
                                        ConfigProvider.getInstance().getConfig())));
    }

    public static void onDeviceRestartRequest(Context ctx) {
        ctx.status(HardwareManager.getInstance().restartDevice() ? 204 : 500);
    }

    @Json
    record CameraNicknameChangeRequest(String name, String cameraUniqueName) {}

    public static void onCameraNicknameChangeRequest(Context ctx) {
        try {
            CameraNicknameChangeRequest request =
                    ctx.bodyAsClass(CameraNicknameChangeRequest.class);

            VisionSourceManager.getInstance()
                    .vmm
                    .getModule(request.cameraUniqueName)
                    .setCameraNickname(request.name);
            ctx.status(200);
            ctx.result("Successfully changed the camera name to: " + request.name);
            logger.info("Successfully changed the camera name to: " + request.name);
        } catch (IllegalStateException | JsonException e) {
            ctx.status(400).result("Invalid JSON format");
            logger.error("Failed to process camera nickname change request", e);
        } catch (Exception e) {
            ctx.status(500).result("Failed to change camera nickname");
            logger.error("Unexpected error while changing camera nickname", e);
        }
    }

    /**
     * The calibration to serve for a resolution: the pending calibration while a calibration
     * session is active (it is cleared when the session ends), otherwise the saved calibration.
     */
    private static CameraCalibrationCoefficients getActiveCalibration(
            String cameraUniqueName, double width, double height) {
        var module = VisionSourceManager.getInstance().vmm.getModule(cameraUniqueName);
        if (module == null) {
            return null;
        }

        var pending = module.getPendingCalibration();
        if (pending != null
                && Math.abs(pending.resolution.width - width) < 1e-4
                && Math.abs(pending.resolution.height - height) < 1e-4) {
            return pending;
        }
        return module.getStateAsCameraConfig().calibrations.stream()
                .filter(
                        it ->
                                Math.abs(it.resolution.width - width) < 1e-4
                                        && Math.abs(it.resolution.height - height) < 1e-4)
                .findFirst()
                .orElse(null);
    }

    /**
     * Get the calibration JSON for a specific observation. Excludes camera image data
     *
     * <p>This is excluded from UICalibrationCoefficients by default to save bandwidth on large
     * calibrations
     */
    public static void onCalibrationJsonRequest(Context ctx) {
        String cameraUniqueName = ctx.queryParam("cameraUniqueName");
        var width = Integer.parseInt(ctx.queryParam("width"));
        var height = Integer.parseInt(ctx.queryParam("height"));

        var calList = getActiveCalibration(cameraUniqueName, width, height);
        if (calList == null) {
            ctx.status(404);
            return;
        }

        ctx.contentType("application/json");
        ctx.json(calList);
        ctx.status(200);
    }

    public static void onUncertaintyJsonRequest(Context ctx) {
        String cameraUniqueName = ctx.queryParam("cameraUniqueName");
        var width = Integer.parseInt(ctx.queryParam("width"));
        var height = Integer.parseInt(ctx.queryParam("height"));

        var calList = getActiveCalibration(cameraUniqueName, width, height);
        if (calList == null) {
            ctx.status(404);
            return;
        }

        try {
            ctx.json(calList.estimateUncertainty(), Types.listOf(Point3.class));
            ctx.status(200);
        } catch (Exception e) {
            ctx.status(422)
                    .result(
                            "Unable to estimate uncertainty for this calibration: "
                                    + e.getMessage());
            logger.error(
                    "Unable to estimate uncertainty for camera "
                            + cameraUniqueName
                            + " at "
                            + width
                            + "x"
                            + height
                            + ": "
                            + e.getMessage(),
                    e);
        }
    }

    @Json
    record CalibrationRemoveRequest(int width, int height, String cameraUniqueName) {}

    public static void onCalibrationRemoveRequest(Context ctx) {
        try {
            CalibrationRemoveRequest request = ctx.bodyAsClass(CalibrationRemoveRequest.class);

            logger.info(
                    "Attempting to remove calibration for camera: "
                            + request.cameraUniqueName
                            + " with a resolution of "
                            + request.width
                            + "x"
                            + request.height);

            VisionSourceManager.getInstance()
                    .vmm
                    .getModule(request.cameraUniqueName)
                    .removeCalibrationFromConfig(new Size(request.width, request.height));

            ctx.status(200);
            ctx.result(
                    "Successfully removed calibration for resolution: "
                            + request.width
                            + "x"
                            + request.height);
            logger.info(
                    "Successfully removed calibration for resolution: "
                            + request.width
                            + "x"
                            + request.height);
        } catch (IllegalStateException | JsonException e) {
            ctx.status(400).result("Invalid JSON format");
            logger.error("Failed to process calibration removed request", e);
        } catch (Exception e) {
            ctx.status(500).result("Failed to removed calibration");
            logger.error("Unexpected error while attempting to remove calibration", e);
        }
    }

    public static void onCalibrationSnapshotRequest(Context ctx) {
        String cameraUniqueName = ctx.queryParam("cameraUniqueName");
        var width = Integer.parseInt(ctx.queryParam("width"));
        var height = Integer.parseInt(ctx.queryParam("height"));
        Integer observationIdx = Integer.parseInt(ctx.queryParam("snapshotIdx"));

        var calList = getActiveCalibration(cameraUniqueName, width, height);
        if (calList == null || calList.observations.size() < observationIdx) {
            ctx.status(404);
            return;
        }

        // encode as jpeg to save even more space. reduces size of a 1280p image from 300k to 25k
        var mat = calList.observations.get(observationIdx).annotateImage();
        if (mat == null) {
            ctx.status(404);
            return;
        }

        var jpegBytes = new MatOfByte();
        Imgcodecs.imencode(
                ".jpg", mat, jpegBytes, new MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, 60));
        ctx.result(jpegBytes.toArray());

        mat.release();
        jpegBytes.release();

        ctx.status(200);
    }

    public static void onCalibrationExportRequest(Context ctx) {
        String cameraUniqueName = ctx.queryParam("cameraUniqueName");
        var width = Integer.parseInt(ctx.queryParam("width"));
        var height = Integer.parseInt(ctx.queryParam("height"));

        var cc =
                VisionSourceManager.getInstance()
                        .vmm
                        .getModule(cameraUniqueName)
                        .getStateAsCameraConfig();

        CameraCalibrationCoefficients calList =
                cc.calibrations.stream()
                        .filter(
                                it ->
                                        Math.abs(it.resolution.width - width) < 1e-4
                                                && Math.abs(it.resolution.height - height) < 1e-4)
                        .findFirst()
                        .orElse(null);

        if (calList == null) {
            ctx.status(404);
            return;
        }

        var filename = "photon_calibration_" + cc.uniqueName + "_" + width + "x" + height + ".json";
        ctx.contentType("application/json");
        ctx.header("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        ctx.json(calList);

        ctx.status(200);
    }

    public static void onImageSnapshotsRequest(Context ctx) {
        List<ImageSnapshot> snapshots = new ArrayList<>();
        var cameraDirs = ConfigProvider.getInstance().getImageSavePath().toFile().listFiles();

        if (cameraDirs != null) {
            try {
                for (File cameraDir : cameraDirs) {
                    var cameraSnapshots = cameraDir.listFiles();
                    if (cameraSnapshots == null) continue;

                    String cameraUniqueName = cameraDir.getName();

                    for (File snapshot : cameraSnapshots) {
                        var bufferedImage = ImageIO.read(snapshot);
                        var buffer = new ByteArrayOutputStream();
                        ImageIO.write(bufferedImage, "jpg", buffer);
                        byte[] data = buffer.toByteArray();

                        snapshots.add(
                                new ImageSnapshot(snapshot.getName(), cameraUniqueName, data));
                    }
                }
            } catch (IOException e) {
                ctx.status(500);
                ctx.result("Unable to read saved images");
                return;
            }
        }

        ctx.contentType("application/json");
        ctx.json(new ImageSnapshotsResponse(snapshots));
        ctx.status(200);
    }

    /**
     * Create a temporary file using the UploadedFile from Javalin.
     *
     * @param file the uploaded file.
     * @return Temporary file. Empty if the temporary file was unable to be created.
     */
    private static Optional<File> handleTempFileCreation(UploadedFile file) {
        var tempFilePath =
                new File(Path.of(System.getProperty("java.io.tmpdir"), file.filename()).toString());
        boolean makeDirsRes = tempFilePath.getParentFile().mkdirs();

        if (!makeDirsRes && !(tempFilePath.getParentFile().exists())) {
            logger.error(
                    "There was an error while creating "
                            + tempFilePath.getAbsolutePath()
                            + "! Exists: "
                            + tempFilePath.getParentFile().exists());
            return Optional.empty();
        }

        try {
            FileUtils.copyInputStreamToFile(file.content(), tempFilePath);
        } catch (IOException e) {
            logger.error(
                    "There was an error while copying "
                            + file.filename()
                            + " to the temp file "
                            + tempFilePath.getAbsolutePath());
            return Optional.empty();
        }

        return Optional.of(tempFilePath);
    }

    /**
     * Restart the running program. Note that this doesn't actually restart the program itself,
     * instead, it relies on systemd or an equivalent.
     */
    private static void restartProgram() {
        TimedTaskManager.getInstance()
                .addOneShotTask(
                        () -> {
                            if (Platform.isLinux()) {
                                try {
                                    new ShellExec()
                                            .executeBashCommand(
                                                    "systemctl restart photonvision.service");
                                } catch (IOException e) {
                                    logger.error("Could not restart device!", e);
                                    System.exit(0);
                                }
                            } else {
                                System.exit(0);
                            }
                        },
                        0);
    }

    public static void onNukeConfigDirectory(Context ctx) {
        ConfigProvider.getInstance().setWriteTaskEnabled(false);
        ConfigProvider.getInstance().disableFlushOnShutdown();

        Logger.closeAllLoggers();
        if (ConfigProvider.nukeConfigDirectory()) {
            ctx.status(200);
            ctx.result("Successfully nuked config dir");
            restartProgram();
        } else {
            ctx.status(500);
            ctx.result("There was an error while nuking the config directory");
        }
    }

    public static void onNukeOneCamera(Context ctx) {
        try {
            CommonCameraUniqueName request = ctx.bodyAsClass(CommonCameraUniqueName.class);

            logger.warn("Deleting camera name " + request.cameraUniqueName);

            var cameraDir =
                    ConfigProvider.getInstance()
                            .getCalibrationImageSavePath(request.cameraUniqueName)
                            .toFile();
            if (cameraDir.exists()) {
                FileUtils.deleteDirectory(cameraDir);
            }

            VisionSourceManager.getInstance().deleteVisionSource(request.cameraUniqueName);

            ctx.status(200);
        } catch (IOException | IllegalStateException | JsonException e) {
            logger.error("Failed to delete camera", e);
            ctx.status(500);
            ctx.result("Failed to delete camera");
            return;
        }
    }

    public static void onActivateMatchedCameraRequest(Context ctx) {
        logger.info(ctx.queryString());
        try {
            CommonCameraUniqueName request = ctx.bodyAsClass(CommonCameraUniqueName.class);

            if (VisionSourceManager.getInstance()
                    .reactivateDisabledCameraConfig(request.cameraUniqueName)) {
                ctx.status(200);
            } else {
                ctx.status(403);
            }
        } catch (IllegalStateException | JsonException e) {
            ctx.status(401);
            logger.error("Failed to process activate matched camera request", e);
            ctx.result("Failed to process activate matched camera request");
            return;
        }
    }

    @Json
    record AssignUnmatchedCamera(PVCameraInfo cameraInfo) {}

    public static void onAssignUnmatchedCameraRequest(Context ctx) {
        logger.info(ctx.queryString());

        try {
            AssignUnmatchedCamera request = ctx.bodyAsClass(AssignUnmatchedCamera.class);

            if (request.cameraInfo == null) {
                ctx.status(400);
                ctx.result("cameraInfo is required");
                logger.error("cameraInfo is missing in the request");
                return;
            }

            if (VisionSourceManager.getInstance().assignUnmatchedCamera(request.cameraInfo)) {
                ctx.status(200);
                ctx.result("Successfully assigned camera: " + request.cameraInfo);
            } else {
                ctx.status(404);
                ctx.result("Unable to assign camera: " + request.cameraInfo);
            }
        } catch (IllegalStateException | JsonException e) {
            ctx.status(401);
            logger.error("Failed to process assign unmatched camera request", e);
            ctx.result("Failed to process assign unmatched camera request");
            return;
        }
    }

    public static void onUnassignCameraRequest(Context ctx) {
        logger.info(ctx.queryString());
        try {
            CommonCameraUniqueName request = ctx.bodyAsClass(CommonCameraUniqueName.class);

            if (VisionSourceManager.getInstance()
                    .deactivateVisionSource(request.cameraUniqueName)) {
                ctx.status(200);
            } else {
                ctx.status(403);
            }
        } catch (IllegalStateException | JsonException e) {
            ctx.status(401);
            logger.error("Failed to process unassign camera request", e);
            ctx.result("Failed to process unassign camera request");
            return;
        }
    }
}
