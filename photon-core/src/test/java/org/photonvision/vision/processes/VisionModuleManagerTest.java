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

package org.photonvision.vision.processes;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.photonvision.common.LoadJNI;
import org.photonvision.common.configuration.CameraConfiguration;
import org.photonvision.common.configuration.ConfigProvider;
import org.photonvision.common.dataflow.CVPipelineResultConsumer;
import org.photonvision.common.dataflow.DataChangeService;
import org.photonvision.common.dataflow.DataChangeSubscriber;
import org.photonvision.common.dataflow.events.DataChangeEvent;
import org.photonvision.common.dataflow.events.OutgoingUIEvent;
import org.photonvision.common.hardware.HardwareManager;
import org.photonvision.common.util.TestUtils;
import org.photonvision.jni.LibraryLoader;
import org.photonvision.vision.camera.PVCameraInfo;
import org.photonvision.vision.camera.QuirkyCamera;
import org.photonvision.vision.camera.USBCameras.USBCameraSource;
import org.photonvision.vision.frame.FrameProvider;
import org.photonvision.vision.frame.FrameStaticProperties;
import org.photonvision.vision.frame.provider.FileFrameProvider;
import org.photonvision.vision.pipeline.result.CVPipelineResult;
import org.wpilib.vision.camera.VideoMode;

public class VisionModuleManagerTest {
    @BeforeAll
    public static void init() {
        String classpathStr = System.getProperty("java.class.path");
        System.out.print(classpathStr);

        LoadJNI.loadLibraries();
        if (!LibraryLoader.loadTargeting()) fail();
    }

    private static class TestSource extends VisionSource {
        private final FrameProvider provider;

        public TestSource(FrameProvider provider, CameraConfiguration cameraConfiguration) {
            super(cameraConfiguration);
            this.provider = provider;
            if (getCameraConfiguration().cameraQuirks == null)
                getCameraConfiguration().cameraQuirks = QuirkyCamera.DefaultCamera;
        }

        @Override
        public FrameProvider getFrameProvider() {
            return provider;
        }

        @Override
        public VisionSourceSettables getSettables() {
            return new TestSettables(getCameraConfiguration());
        }

        @Override
        public boolean isVendorCamera() {
            return false;
        }

        @Override
        public boolean hasLEDs() {
            return false;
        }

        @Override
        public void remakeSettables() {
            return;
        }

        @Override
        public void release() {
            provider.release();
        }
    }

    private static class TestSettables extends VisionSourceSettables {
        protected TestSettables(CameraConfiguration configuration) {
            super(configuration);
        }

        @Override
        public void setExposureRaw(double exposure) {}

        @Override
        public void setBrightness(int brightness) {}

        @Override
        public void setGain(int gain) {}

        @Override
        public VideoMode getCurrentVideoMode() {
            return new VideoMode(0, 320, 240, 254);
        }

        @Override
        public void setVideoModeInternal(VideoMode videoMode) {
            this.frameStaticProperties =
                    new FrameStaticProperties(getCurrentVideoMode(), getFOV(), null);
        }

        @Override
        public List<VideoMode> getAllVideoModes() {
            var ret = new ArrayList<VideoMode>();
            ret.add(getCurrentVideoMode());
            return ret;
        }

        @Override
        public void setAutoExposure(boolean cameraAutoExposure) {}

        @Override
        public double getMinExposureRaw() {
            return 1;
        }

        @Override
        public double getMaxExposureRaw() {
            return 1234;
        }

        @Override
        public void setAutoWhiteBalance(boolean autowb) {}

        @Override
        public void setWhiteBalanceTemp(double temp) {}

        @Override
        public double getMaxWhiteBalanceTemp() {
            return 1;
        }

        @Override
        public double getMinWhiteBalanceTemp() {
            return 2;
        }
    }

    private static class TestDataConsumer implements CVPipelineResultConsumer {
        private CVPipelineResult result;

        @Override
        public void accept(CVPipelineResult result) {
            this.result = result;
        }
    }

    @Test
    public void setupManager() {
        ConfigProvider.getInstance().load();

        var config_manager_conf = ConfigProvider.getInstance().getConfig();
        HardwareManager.initialize(
                config_manager_conf.getHardwareConfig(), config_manager_conf.getHardwareSettings());

        try (var vmm = new VisionModuleManager()) {
            var conf = new CameraConfiguration(PVCameraInfo.fromFileInfo("Foo", "Bar"));
            var ffp =
                    new FileFrameProvider(
                            TestUtils.getWPIImagePath(
                                    TestUtils.WPI2019Image.kCargoStraightDark72in_HighRes, false),
                            TestUtils.WPI2019Image.FOV);

            var testSource = new TestSource(ffp, conf);
            var module0DataConsumer = new TestDataConsumer();
            vmm.addSource(testSource, List.of(module0DataConsumer));

            sleep(1500);

            assertNotNull(module0DataConsumer.result);
            TestUtils.printTestResults(module0DataConsumer.result);
        }
    }

    @Test
    public void testMultipleStreamIndex() {
        ConfigProvider.getInstance().load();

        try (var vmm = new VisionModuleManager()) {
            var conf = new CameraConfiguration(PVCameraInfo.fromFileInfo("Foo", "Bar"));
            conf.streamIndex = 1;
            var ffp =
                    new FileFrameProvider(
                            TestUtils.getWPIImagePath(
                                    TestUtils.WPI2019Image.kCargoStraightDark72in_HighRes, false),
                            TestUtils.WPI2019Image.FOV);
            var testSource = new TestSource(ffp, conf);

            var conf2 = new CameraConfiguration(PVCameraInfo.fromFileInfo("Foo2", "Bar2"));
            conf2.streamIndex = 0;
            var ffp2 =
                    new FileFrameProvider(
                            TestUtils.getWPIImagePath(
                                    TestUtils.WPI2019Image.kCargoStraightDark72in_HighRes, false),
                            TestUtils.WPI2019Image.FOV);
            var testSource2 = new TestSource(ffp2, conf2);

            var conf3 = new CameraConfiguration(PVCameraInfo.fromFileInfo("Foo3", "Bar3"));
            conf3.streamIndex = 0;
            var ffp3 =
                    new FileFrameProvider(
                            TestUtils.getWPIImagePath(
                                    TestUtils.WPI2019Image.kCargoStraightDark72in_HighRes, false),
                            TestUtils.WPI2019Image.FOV);
            var testSource3 = new TestSource(ffp3, conf3);

            // Arducam OV9281 UC844 raspberry pi test.
            var conf4 = new CameraConfiguration(PVCameraInfo.fromFileInfo("Left", "/dev/video1"));
            USBCameraSource usbSimulation = new MockUsbCameraSource(conf4, 0x6366, 0x0c45);

            var conf5 = new CameraConfiguration(PVCameraInfo.fromFileInfo("Right", "/dev/video2"));
            USBCameraSource usbSimulation2 = new MockUsbCameraSource(conf5, 0x6366, 0x0c45);

            var modules =
                    List.of(testSource, testSource2, testSource3, usbSimulation, usbSimulation2)
                            .stream()
                            .map(vmm::addSource)
                            .toList();

            System.out.println(
                    Arrays.toString(
                            modules.stream()
                                    .map(it -> it.getCameraConfiguration().streamIndex)
                                    .toArray()));
            var idxs = modules.stream().map(it -> it.getCameraConfiguration().streamIndex).toList();

            assertTrue(usbSimulation.equals(usbSimulation));
            assertTrue(!usbSimulation.equals(usbSimulation2));

            assertTrue(idxs.contains(0));
            assertTrue(idxs.contains(1));
            assertTrue(idxs.contains(2));
            assertTrue(idxs.contains(3));
            assertTrue(idxs.contains(4));
        }
    }

    private void sleep(int millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            // ignored
        }
    }

    @Test
    public void testBroadcastCalibrationState() throws Exception {
        ConfigProvider.getInstance().load();

        var events = new LinkedBlockingQueue<Object>();
        var subscriber =
                new DataChangeSubscriber() {
                    @Override
                    public <T> void onDataChangeEvent(DataChangeEvent<T> event) {
                        if (event instanceof OutgoingUIEvent<T> uiEvent
                                && uiEvent.propertyName.equals("calibrationData")) {
                            events.add(uiEvent.data);
                        }
                    }
                };
        var handle = DataChangeService.getInstance().addSubscriber(subscriber);

        var vmm = new VisionModuleManager();
        var first = addTestModule(vmm, "first");
        var second = addTestModule(vmm, "second");

        vmm.broadcastCalibrationState();
        assertNull(events.poll(500, TimeUnit.MILLISECONDS));

        startCalibrationMode(first);
        vmm.broadcastCalibrationState();
        assertNotNull(events.poll(5, TimeUnit.SECONDS));

        startCalibrationMode(second);
        vmm.broadcastCalibrationState();
        assertNull(events.poll(500, TimeUnit.MILLISECONDS));

        handle.stop();
        vmm.close();
    }

    private static VisionModule addTestModule(VisionModuleManager vmm, String name) {
        var config = new CameraConfiguration(PVCameraInfo.fromFileInfo(name, name));
        var frameProvider =
                new FileFrameProvider(
                        TestUtils.getWPIImagePath(
                                TestUtils.WPI2019Image.kCargoStraightDark19in, false),
                        TestUtils.WPI2019Image.FOV);
        return vmm.addSource(new TestSource(frameProvider, config));
    }

    private static void startCalibrationMode(VisionModule module) {
        module.pipelineManager.setCalibrationMode(true);
        // The switch is applied the next time the current pipeline is fetched
        module.pipelineManager.getCurrentPipeline();
    }
}
