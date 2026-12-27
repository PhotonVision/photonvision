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

package org.photonvision.common.hardware;

import com.diozero.api.DeviceAlreadyOpenedException;
import com.diozero.api.DeviceMode;
import com.diozero.api.NoSuchDeviceException;
import com.diozero.internal.spi.NativeDeviceFactoryInterface;
import com.diozero.sbc.BoardPinInfo;
import com.diozero.sbc.DeviceFactoryHelper;
import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.photonvision.common.configuration.ConfigProvider;
import org.photonvision.common.configuration.HardwareConfig;
import org.photonvision.common.configuration.HardwareSettings;
import org.photonvision.common.configuration.StatusLedConfig;
import org.photonvision.common.dataflow.networktables.NTDataChangeListener;
import org.photonvision.common.dataflow.networktables.NetworkTablesManager;
import org.photonvision.common.hardware.gpio.CustomAdapter;
import org.photonvision.common.hardware.gpio.CustomDeviceFactory;
import org.photonvision.common.hardware.statusLED.StatusLED;
import org.photonvision.common.logging.LogGroup;
import org.photonvision.common.logging.Logger;
import org.photonvision.common.util.ShellExec;
import org.wpilib.networktables.IntegerPublisher;
import org.wpilib.networktables.IntegerSubscriber;

public class HardwareManager implements AutoCloseable {
    private static HardwareManager instance;

    private final ShellExec shellExec = new ShellExec(true, false);
    private static final Logger logger = new Logger(HardwareManager.class, LogGroup.General);

    private final HardwareConfig hardwareConfig;
    private final HardwareSettings hardwareSettings;

    private final LinkedHashMap<String, PhotonStatus> activeErrors;
    private final Optional<StatusLED> statusLED;

    private final IntegerSubscriber ledModeRequest;

    private final IntegerPublisher ledModeState;

    private final Optional<NTDataChangeListener> ledModeListener;

    public final Optional<VisionLED> visionLED;

    private HardwareManager(HardwareConfig hardwareConfig, HardwareSettings hardwareSettings) {
        this.hardwareConfig = hardwareConfig;
        this.hardwareSettings = hardwareSettings;

        ledModeRequest =
                NetworkTablesManager.getInstance()
                        .kRootTable
                        .getIntegerTopic("ledModeRequest")
                        .subscribe(-1);
        ledModeState =
                NetworkTablesManager.getInstance()
                        .kRootTable
                        .getIntegerTopic("ledModeState")
                        .publish();
        ledModeState.set(VisionLEDMode.kDefault.value);

        activeErrors = new LinkedHashMap<>();
        activeErrors.put("Uninitialized", PhotonStatus.GENERIC_ERROR);

        // Device factory is lazy to prevent creating one if it will go unused.
        Supplier<NativeDeviceFactoryInterface> lazyDeviceFactory =
                new Supplier<NativeDeviceFactoryInterface>() {
                    NativeDeviceFactoryInterface deviceFactory = null;

                    @Override
                    public NativeDeviceFactoryInterface get() {
                        if (deviceFactory == null) {
                            if (hardwareConfig.hasGPIOCommandsConfigured()) {
                                deviceFactory = HardwareManager.configureCustomGPIO(hardwareConfig);
                            } else {
                                deviceFactory = DeviceFactoryHelper.getNativeDeviceFactory();
                            }
                        }

                        return deviceFactory;
                    }
                };

        Optional<StatusLED> tempStatusLED = Optional.empty();
        try {
            tempStatusLED =
                    hardwareConfig.statusLEDConfig.map(it -> it.create(lazyDeviceFactory.get()));
        } catch (DeviceAlreadyOpenedException | NoSuchDeviceException e) {
            logger.error("Status LED initialization failed, skipping", e);
        }
        statusLED = tempStatusLED;

        if (statusLED.isPresent()) {
            Runtime.getRuntime()
                    .addShutdownHook(
                            new Thread(
                                    () -> {
                                        HardwareManager.getInstance()
                                                .setError("Shutdown", PhotonStatus.GENERIC_ERROR);
                                    }));
        }

        var hasBrightnessRange = hardwareConfig.ledBrightnessRange.size() == 2;
        Optional<VisionLED> tempVisionLED = Optional.empty();
        try {
            tempVisionLED =
                    hardwareConfig.ledPins.isEmpty()
                            ? Optional.empty()
                            : Optional.of(
                                    new VisionLED(
                                            lazyDeviceFactory.get(),
                                            hardwareConfig.ledPins,
                                            hardwareConfig.ledsCanDim,
                                            hasBrightnessRange
                                                    ? hardwareConfig.ledBrightnessRange.get(0)
                                                    : 0,
                                            hasBrightnessRange
                                                    ? hardwareConfig.ledBrightnessRange.get(1)
                                                    : 100,
                                            hardwareConfig.ledPWMFrequency,
                                            ledModeState::set));
        } catch (DeviceAlreadyOpenedException | NoSuchDeviceException e) {
            logger.error("Vision LED initialization failed, skipping", e);
        }
        visionLED = tempVisionLED;

        ledModeListener =
                visionLED.map(
                        visionLED ->
                                new NTDataChangeListener(
                                        NetworkTablesManager.getInstance().kRootTable.getInstance(),
                                        ledModeRequest,
                                        visionLED::onLedModeChange));

        Runtime.getRuntime().addShutdownHook(new Thread(this::onJvmExit));

        visionLED.ifPresent(
                visionLED -> {
                    visionLED.setBrightness(hardwareSettings.ledBrightnessPercentage);
                    visionLED.blink(85, 4); // bootup blink
                });

        // Start hardware metrics thread (Disabled until implemented)
        // if (Platform.isLinux()) MetricsPublisher.getInstance().startTask();
    }

    public static HardwareManager getInstance() {
        if (instance == null) {
            throw new IllegalStateException(
                    "HardwareManager not initialized! Call initialize() first.");
        }
        return instance;
    }

    public static void initialize(
            HardwareConfig hardwareConfig, HardwareSettings hardwareSettings) {
        if (instance != null) {
            logger.warn("HardwareManager already initialized, replacing!");
            instance.close();
        }
        if (hardwareConfig == null || hardwareSettings == null) {
            throw new IllegalArgumentException(
                    "HardwareConfig and HardwareSettings must not be null when initializing HardwareManager.");
        }
        instance = new HardwareManager(hardwareConfig, hardwareSettings);
    }

    public static NativeDeviceFactoryInterface configureCustomGPIO(HardwareConfig hardwareConfig) {
        // Create a new adapter and device factory using the commands from hardwareConfig
        CustomAdapter adapter =
                new CustomAdapter(
                        hardwareConfig.getGPIOCommand,
                        hardwareConfig.setGPIOCommand,
                        hardwareConfig.setPWMCommand,
                        hardwareConfig.setPWMFrequencyCommand,
                        hardwareConfig.setPWMFrequencyCommand);
        CustomDeviceFactory deviceFactory = new CustomDeviceFactory(adapter);
        BoardPinInfo pinInfo = deviceFactory.getBoardPinInfo();

        // Populate pin info according to hardware config
        for (int pin : hardwareConfig.ledPins) {
            if (hardwareConfig.ledsCanDim) {
                pinInfo.addGpioPinInfo(
                        pin, pin, List.of(DeviceMode.PWM_OUTPUT, DeviceMode.DIGITAL_OUTPUT));
            } else {
                pinInfo.addGpioPinInfo(pin, pin, List.of(DeviceMode.DIGITAL_OUTPUT));
            }
        }
        for (int pin :
                hardwareConfig
                        .statusLEDConfig
                        .map(StatusLedConfig::pins)
                        .orElseGet(() -> new int[0])) {
            pinInfo.addGpioPinInfo(pin, pin, List.of(DeviceMode.DIGITAL_OUTPUT));
        }

        return deviceFactory;
    }

    public void setBrightnessPercent(int percent) {
        if (percent != hardwareSettings.ledBrightnessPercentage) {
            hardwareSettings.ledBrightnessPercentage = percent;
            visionLED.ifPresent(visionLED -> visionLED.setBrightness(percent));
            ConfigProvider.getInstance().requestSave();
            logger.info("Setting led brightness to " + percent + "%");
        }
    }

    private void onJvmExit() {
        logger.info("Shutting down LEDs...");
        visionLED.ifPresent(visionLED -> visionLED.setState(false));

        ConfigProvider.getInstance().onJvmExit();
    }

    public boolean restartDevice() {
        if (Platform.isLinux()) {
            try {
                return shellExec.executeBashCommand("reboot now") == 0;
            } catch (IOException e) {
                logger.error("Could not restart device!", e);
                return false;
            }
        }
        try {
            return shellExec.executeBashCommand(hardwareConfig.restartHardwareCommand) == 0;
        } catch (IOException e) {
            logger.error("Could not restart device!", e);
            return false;
        }
    }

    // API's supporting status LEDs

    private Set<String> pipelineTargets = new HashSet<String>();
    private boolean ntConnected = false;

    public void setTargetsVisibleStatus(String uniqueName, boolean hasTargets) {
        if (hasTargets) {
            pipelineTargets.add(uniqueName);
        } else {
            pipelineTargets.remove(uniqueName);
        }
        updateStatus();
    }

    public void setNTConnected(boolean isConnected) {
        ntConnected = isConnected;
        updateStatus();
    }

    public void setError(String id, boolean active, PhotonStatus status) {
        if (active) {
            setError(id, status);
        } else {
            clearError(id);
        }
    }

    public void setError(String id, PhotonStatus status) {
        activeErrors.put(id, status);
        updateStatus();
    }

    public void clearError(String id) {
        activeErrors.remove(id);
        updateStatus();
    }

    private void updateStatus() {
        if (statusLED.isEmpty()) {
            return;
        }
        PhotonStatus status;
        if (activeErrors.isEmpty()) {
            boolean anyTarget = !pipelineTargets.isEmpty();
            if (ntConnected) {
                if (anyTarget) {
                    status = PhotonStatus.NT_CONNECTED_TARGETS_VISIBLE;
                } else {
                    status = PhotonStatus.NT_CONNECTED_TARGETS_MISSING;
                }
            } else {
                if (anyTarget) {
                    status = PhotonStatus.NT_DISCONNECTED_TARGETS_VISIBLE;
                } else {
                    status = PhotonStatus.NT_DISCONNECTED_TARGETS_MISSING;
                }
            }
        } else {
            status = activeErrors.firstEntry().getValue();
        }
        statusLED.ifPresent(statusLED -> statusLED.setStatus(status));
    }

    public boolean hasStatusLed() {
        return statusLED.isPresent();
    }

    public void close() {
        ledModeRequest.close();
        ledModeState.close();
        visionLED.ifPresent(VisionLED::close);
        statusLED.ifPresent(StatusLED::close);
    }
}
