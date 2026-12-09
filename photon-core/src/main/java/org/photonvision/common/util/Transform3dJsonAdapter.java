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

package org.photonvision.common.util;

import io.avaje.json.JsonAdapter;
import io.avaje.json.JsonReader;
import io.avaje.json.JsonWriter;
import io.avaje.jsonb.CustomAdapter;
import io.avaje.jsonb.Jsonb;
import org.wpilib.math.geometry.Quaternion;
import org.wpilib.math.geometry.Rotation3d;
import org.wpilib.math.geometry.Transform3d;
import org.wpilib.math.geometry.Translation3d;

// HACK (2027) remove when allwpilib adds @json
@CustomAdapter
public class Transform3dJsonAdapter implements JsonAdapter<Transform3d> {
    public Transform3dJsonAdapter(Jsonb jsonb) {}

    @Override
    public Transform3d fromJson(JsonReader reader) {
        double x = 0;
        double y = 0;
        double z = 0;
        double qw = 1;
        double qx = 0;
        double qy = 0;
        double qz = 0;

        reader.beginObject();
        while (reader.hasNextField()) {
            switch (reader.nextField()) {
                case "x" -> x = reader.readDouble();
                case "y" -> y = reader.readDouble();
                case "z" -> z = reader.readDouble();
                case "qw" -> qw = reader.readDouble();
                case "qx" -> qx = reader.readDouble();
                case "qy" -> qy = reader.readDouble();
                case "qz" -> qz = reader.readDouble();
                default -> reader.skipValue();
            }
        }
        reader.endObject();

        return new Transform3d(
                new Translation3d(x, y, z), new Rotation3d(new Quaternion(qw, qx, qy, qz)));
    }

    @Override
    public void toJson(JsonWriter writer, Transform3d value) {
        var translation = value.getTranslation();
        var rotation = value.getRotation();
        var quaternion = rotation.getQuaternion();

        writer.beginObject();
        writer.name("x");
        writer.value(translation.getX());
        writer.name("y");
        writer.value(translation.getY());
        writer.name("z");
        writer.value(translation.getZ());
        writer.name("qw");
        writer.value(quaternion.getW());
        writer.name("qx");
        writer.value(quaternion.getX());
        writer.name("qy");
        writer.value(quaternion.getY());
        writer.name("qz");
        writer.value(quaternion.getZ());
        writer.name("angle_x");
        writer.value(rotation.getX());
        writer.name("angle_y");
        writer.value(rotation.getY());
        writer.name("angle_z");
        writer.value(rotation.getZ());
        writer.endObject();
    }
}
