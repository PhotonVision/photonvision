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

import io.avaje.jsonb.Types;
import java.lang.reflect.Type;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import org.photonvision.server.DataSocketHandler.WSPipelineSettings;
import org.photonvision.vision.pipeline.PipelineType;
import org.photonvision.vision.pipeline.UICalibrationData;
import org.wpilib.util.Pair;

public enum DataSocketMessageType {
    SMT_DRIVERMODE("driverMode", Boolean.class),
    SMT_CURRENTCAMERA("currentCamera", Integer.class),
    SMT_CHANGECAMERANAME("changeCameraName", String.class),
    SMT_CURRENTPIPELINE("currentPipeline", Integer.class),
    SMT_ADDNEWPIPELINE(
            "addNewPipeline",
            Types.newParameterizedType(Pair.class, String.class, PipelineType.class)),
    SMT_DUPLICATEPIPELINE("duplicatePipeline", Integer.class),
    SMT_CHANGEPIPELINENAME("changePipelineName", String.class),
    SMT_CHANGEPIPELINETYPE("pipelineType", Integer.class),
    SMT_PIPELINESETTINGCHANGE("changePipelineSetting", WSPipelineSettings.class),
    SMT_DELETECURRENTPIPELINE("deleteCurrentPipeline"),
    SMT_STARTPNPCALIBRATION("startPnpCalibration", UICalibrationData.class),
    SMT_SAVEINPUTSNAPSHOT("saveInputSnapshot"),
    SMT_SAVEOUTPUTSNAPSHOT("saveOutputSnapshot"),
    SMT_TAKECALIBRATIONSNAPSHOT("takeCalibrationSnapshot"),
    SMT_CHANGEBRIGHTNESS("enabledLEDPercentage", Integer.class),
    SMT_ROBOTOFFSETPOINT("robotOffsetPoint", Integer.class);

    public final String entryKey;
    public final Type dataType;

    DataSocketMessageType(String entryKey, Type dataType) {
        this.entryKey = entryKey;
        this.dataType = dataType;
    }

    DataSocketMessageType(String entryKey) {
        this(entryKey, Void.TYPE);
    }

    private static final Map<String, DataSocketMessageType> entryKeyToValueMap = new HashMap<>();

    static {
        for (var value : EnumSet.allOf(DataSocketMessageType.class)) {
            entryKeyToValueMap.put(value.entryKey, value);
        }
    }

    public static DataSocketMessageType fromEntryKey(String entryKey) {
        return entryKeyToValueMap.get(entryKey);
    }

    // TODO: make names consistent between ws and data change messages
    String dataMessageName() {
        return switch (this) {
            case SMT_DRIVERMODE -> "isDriverMode";
            case SMT_CURRENTCAMERA -> "changeUICamera";
            case SMT_CHANGECAMERANAME -> "cameraNickname";
            case SMT_CURRENTPIPELINE -> "changePipeline";
            case SMT_ADDNEWPIPELINE -> "newPipelineInfo";
            case SMT_DUPLICATEPIPELINE -> "duplicatePipeline";
            case SMT_CHANGEPIPELINENAME -> "pipelineName";
            case SMT_CHANGEPIPELINETYPE -> "changePipelineType";
            case SMT_PIPELINESETTINGCHANGE -> null;
            case SMT_DELETECURRENTPIPELINE -> "deleteCurrPipeline";
            case SMT_STARTPNPCALIBRATION -> "startCalibration";
            case SMT_SAVEINPUTSNAPSHOT -> "saveInputSnapshot";
            case SMT_SAVEOUTPUTSNAPSHOT -> "saveOutputSnapshot";
            case SMT_TAKECALIBRATIONSNAPSHOT -> "takeCalSnapshot";
            case SMT_CHANGEBRIGHTNESS -> null;
            case SMT_ROBOTOFFSETPOINT -> "robotOffsetPoint";
        };
    }
}
