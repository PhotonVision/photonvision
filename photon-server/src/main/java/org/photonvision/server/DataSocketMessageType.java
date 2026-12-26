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
import org.photonvision.vision.pipeline.PipelineType;
import org.photonvision.vision.pipeline.UICalibrationData;
import org.wpilib.util.Pair;

public enum DataSocketMessageType {
    SMT_SETCAMERANICKNAME("setCameraNickname", String.class), // Duplicated by setNickname HTTP endpoint
    SMT_SETDRIVERMODE("setDriverMode", Boolean.class),
    SMT_SELECTPIPELINE("selectPipeline", Integer.class),
    SMT_CREATEPIPELINE(
            "createPipeline",
            Types.newParameterizedType(Pair.class, String.class, PipelineType.class)),
    SMT_DUPLICATEPIPELINE("duplicatePipeline", Integer.class),
    SMT_SETPIPELINENAME("setPipelineName", String.class),
    SMT_CHANGEPIPELINESETTING("changePipelineSetting", Types.mapOf(Object.class)),
    SMT_CHANGEPIPELINETYPE("changePipelineType", Integer.class),
    SMT_DELETECURRENTPIPELINE("deleteCurrentPipeline"),
    SMT_STARTCALIBRATION("startCalibration", UICalibrationData.class),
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
        this(entryKey, Void.class);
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

    String dataMessageName() {
        return switch (this) {
            case SMT_SETCAMERANICKNAME -> "setCameraNickname";
            case SMT_SETDRIVERMODE -> "setDriverMode";
            case SMT_SELECTPIPELINE -> "selectPipeline";
            case SMT_CREATEPIPELINE -> "createPipeline";
            case SMT_DUPLICATEPIPELINE -> "duplicatePipeline";
            case SMT_SETPIPELINENAME -> "setPipelineName";
            case SMT_CHANGEPIPELINESETTING -> null;
            case SMT_CHANGEPIPELINETYPE -> "changePipelineType";
            case SMT_DELETECURRENTPIPELINE -> "deleteCurrentPipeline";
            case SMT_STARTCALIBRATION -> "startCalibration";
            case SMT_SAVEINPUTSNAPSHOT -> "saveInputSnapshot";
            case SMT_SAVEOUTPUTSNAPSHOT -> "saveOutputSnapshot";
            case SMT_TAKECALIBRATIONSNAPSHOT -> "takeCalibrationSnapshot";
            case SMT_CHANGEBRIGHTNESS -> null;
            case SMT_ROBOTOFFSETPOINT -> "robotOffsetPoint";
        };
    }
}
