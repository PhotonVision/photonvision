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

import io.avaje.json.JsonAdapter;
import io.avaje.json.JsonReader;
import io.avaje.json.JsonWriter;
import io.avaje.jsonb.CustomAdapter;

// This is temporary since a future version of Avaje will probably include it
@CustomAdapter
public final class VoidAdapter implements JsonAdapter<Void> {
    @Override
    public Void fromJson(JsonReader reader) {
        throw new IllegalStateException("Void is not constructable");
    }

    @Override
    public void toJson(JsonWriter writer, Void value) {
        throw new IllegalStateException("Void is not constructable");
    }

    @Override
    public String toString() {
        return "JsonAdapter(Void)";
    }
}
