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

package org.photonvision.common.configuration.migrations;

import io.avaje.json.JsonAdapter;
import io.avaje.json.JsonReader;
import io.avaje.json.JsonWriter;
import io.avaje.json.node.JsonDouble;
import io.avaje.json.node.JsonLong;
import io.avaje.json.node.JsonNodeMapper;
import io.avaje.json.node.JsonNumber;
import java.math.BigDecimal;

final class JsonNodeMapperFactory {
    private JsonNodeMapperFactory() {}

    /**
     * Creates a JSON node mapper that uses {@link JsonLong} for integral numbers and {@link
     * JsonDouble} for fractional numbers. This is required because the default aveje JSON mapper
     * converts doubles that end in .0 to longs, which causes an unintentional change in the JSON
     * representation during migrations.
     *
     * @return a configured JSON node mapper
     */
    static JsonNodeMapper create() {
        return JsonNodeMapper.builder()
                .numberAdapter(
                        new JsonAdapter<JsonNumber>() {
                            @Override
                            public JsonNumber fromJson(JsonReader reader) {
                                BigDecimal number = reader.readDecimal();
                                if (number.scale() != 0) {
                                    return JsonDouble.of(number.doubleValue());
                                }
                                return JsonLong.of(number.longValue());
                            }

                            @Override
                            public void toJson(JsonWriter writer, JsonNumber value) {
                                value.toJson(writer);
                            }
                        })
                .build();
    }
}
