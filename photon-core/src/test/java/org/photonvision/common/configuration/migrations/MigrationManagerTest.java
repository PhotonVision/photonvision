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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MigrationManagerTest {
    @TempDir private Path tempDir;

    @Test
    void appliesStringDefaultsWithoutJsonQuotes() throws Exception {
        Path configDir = tempDir.resolve("conf.d");
        Path databaseDir = tempDir.resolve("settings");
        Files.createDirectories(configDir);
        Files.createDirectories(databaseDir);
        Files.writeString(
                configDir.resolve("photon.json"),
                """
                {
                  "user_version": 1,
                  "tables": [
                    {
                      "table": "settings",
                      "rows": [
                        {
                          "config_name": "hardwareSettings",
                          "contents": {
                            "ledBrightnessPercentage": 100
                          }
                        }
                      ]
                    }
                  ]
                }
                """);

        MigrationManager manager =
                new MigrationManager(1, "CREATE TABLE settings (config_name TEXT, contents TEXT);");
        Path database = databaseDir.resolve("photon.sqlite");
        manager.run("jdbc:sqlite:" + database.toAbsolutePath());

        try (var connection =
                        DriverManager.getConnection("jdbc:sqlite:" + database.toAbsolutePath());
                var statement = connection.createStatement();
                var result = statement.executeQuery("SELECT config_name, contents FROM settings")) {
            assertEquals("hardwareSettings", result.getString("config_name"));
            assertEquals("{\"ledBrightnessPercentage\":100}", result.getString("contents"));
        }
    }

    @Test
    void doublesRoundTripCorrectly() throws Exception {
        Path configDir = tempDir.resolve("conf.d");
        Path databaseDir = tempDir.resolve("settings");
        Files.createDirectories(configDir);
        Files.createDirectories(databaseDir);
        Files.writeString(
                configDir.resolve("photon.json"),
                """
                {
                  "user_version": 1,
                  "tables": [
                    {
                      "table": "settings",
                      "rows": [
                        {
                          "config_name": "hardwareSettings",
                          "contents": {
                            "ledBrightnessPercentage": 100.0
                          }
                        }
                      ]
                    }
                  ]
                }
                """);

        MigrationManager manager =
                new MigrationManager(1, "CREATE TABLE settings (config_name TEXT, contents TEXT);");
        Path database = databaseDir.resolve("photon.sqlite");
        manager.run("jdbc:sqlite:" + database.toAbsolutePath());

        try (var connection =
                        DriverManager.getConnection("jdbc:sqlite:" + database.toAbsolutePath());
                var statement = connection.createStatement();
                var result = statement.executeQuery("SELECT config_name, contents FROM settings")) {
            assertEquals("hardwareSettings", result.getString("config_name"));
            assertEquals("{\"ledBrightnessPercentage\":100.0}", result.getString("contents"));
        }
    }
}
