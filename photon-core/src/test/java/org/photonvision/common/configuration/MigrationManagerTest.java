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

package org.photonvision.common.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.photonvision.common.logging.LogGroup;
import org.photonvision.common.logging.LogLevel;
import org.photonvision.common.logging.Logger;
import org.photonvision.common.util.TestUtils;

class MigrationManagerTest {
    @TempDir private Path tempDir;

    @BeforeAll
    public static void init() {
        var logLevel = LogLevel.DEBUG;
        Logger.setLevel(LogGroup.Camera, logLevel);
        Logger.setLevel(LogGroup.WebServer, logLevel);
        Logger.setLevel(LogGroup.VisionModule, logLevel);
        Logger.setLevel(LogGroup.Data, logLevel);
        Logger.setLevel(LogGroup.Config, logLevel);
        Logger.setLevel(LogGroup.General, logLevel);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "2026.3.4-windows",
                "2025.3.1-old-nnmm",
                "2026.3.4-apriltag",
                "202704-arucopipeline"
            })
    public void testDefaultsFromJson(String configName)
            throws IOException, InterruptedException, SQLException {
        var sourceDb =
                TestUtils.getConfigDirectoriesPath(false)
                        .resolve(configName)
                        .resolve("photon.sqlite");
        var defaultsFolder = tempDir.resolve("conf.d");
        var configFolder = tempDir.resolve("photonvision_config");
        var settingsDb = configFolder.resolve(sourceDb.getFileName());
        var comparisonDb = configFolder.resolve("fromSql.sqlite");

        Files.createDirectories(defaultsFolder);
        Files.createDirectories(configFolder);

        convertSqlToJson(sourceDb, defaultsFolder);

        // directly migrate the test database and move it so that there is no photon.sqlite file in
        // the config directory
        System.out.println("*** Migrating test database ***");
        Files.copy(sourceDb, settingsDb);
        var provider = new ConfigProvider(configFolder);
        provider.closeForTesting();
        assertTrue(Files.isRegularFile(settingsDb));
        Files.move(settingsDb, comparisonDb);
        assertFalse(Files.exists(settingsDb));
        // some of the test databases have JSON in pretty form, which causes the comparisons to
        // fail, so make sure that the JSON is in compact form
        normalizeJson(comparisonDb);

        // migrate again without the source, which should create the database from the JSON defaults
        System.out.print(
                "\n*** Creating new database and seeding it from the JSON defaults file ***");
        provider = new ConfigProvider(configFolder);
        provider.closeForTesting();
        assertTrue(Files.isRegularFile(settingsDb));

        // compare the two databases
        try (Connection conn =
                DriverManager.getConnection("jdbc:sqlite:" + settingsDb.toString())) {
            Statement stmt = conn.createStatement();
            stmt.execute(
                    "ATTACH DATABASE '" + comparisonDb.toString().replace("'", "''") + "' AS db2;");
            assertFalse(compareSchema(stmt), "The database schema are different.");
            assertFalse(compareData(conn, stmt), "The database contents are different.");
        }
    }

    /*****************
     * Helper methods
     ******************/
    private void convertSqlToJson(Path sourceDb, Path defaultsFolder)
            throws IOException, InterruptedException {
        ProcessBuilder converter =
                new ProcessBuilder(
                        "python3",
                        "scripts/pvdbx.py",
                        "-o",
                        defaultsFolder.toString(),
                        sourceDb.toString());
        converter.redirectErrorStream(true);

        Process process = converter.start();

        String output;
        try (BufferedReader reader =
                new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            output = reader.lines().collect(Collectors.joining("\n"));
        }

        int exitCode = process.waitFor();
        if (!output.isEmpty()) {
            System.out.println("pvdbx output: \n" + output);
        }

        assertEquals(0, exitCode, "pvdbx.py failed.");
    }

    private boolean compareSchema(Statement stmt) throws SQLException {
        boolean hasDiff = false;
        String schemaDiffSql =
                """
      SELECT 'Only in DB1 or Modified' AS diff, name, type, sql FROM main.sqlite_master
        WHERE name NOT LIKE 'sqlite_%'
      EXCEPT
      SELECT 'Only in DB1 or Modified' AS diff, name, type, sql FROM db2.sqlite_master
        WHERE name NOT LIKE 'sqlite_%'
      UNION ALL
      SELECT 'Only in DB2 or Modified' AS diff, name, type, sql FROM db2.sqlite_master
        WHERE name NOT LIKE 'sqlite_%'
      EXCEPT
      SELECT 'Only in DB2 or Modified' AS diff, name, type, sql FROM main.sqlite_master
        WHERE name NOT LIKE 'sqlite_%';
      """;

        try (ResultSet rs = stmt.executeQuery(schemaDiffSql)) {
            while (rs.next()) {
                hasDiff = true;
                System.out.printf(
                        "[%s] %s (%s): %s%n",
                        rs.getString("diff"),
                        rs.getString("type"),
                        rs.getString("name"),
                        rs.getString("sql"));
            }
        }
        return hasDiff;
    }

    private boolean compareData(Connection conn, Statement stmt) throws SQLException {
        boolean hasDiff = false;
        int maxLength = 200;
        List<String> commonTables = new ArrayList<>();
        String commonTablesSql =
                """
        SELECT name FROM main.sqlite_master
            WHERE type='table' AND name NOT LIKE 'sqlite_%'
        INTERSECT
        SELECT name FROM db2.sqlite_master
            WHERE type='table' AND name NOT LIKE 'sqlite_%';
        """;

        try (ResultSet rs = stmt.executeQuery(commonTablesSql)) {
            while (rs.next()) {
                var table = rs.getString("name");
                if (!table.equals("dbversion")) {
                    commonTables.add(rs.getString("name"));
                }
            }
        }

        for (String table : commonTables) {
            String dataDiffSql =
                    String.format(
                            """
                SELECT 'In DB1, not DB2' AS source, * FROM (
                    SELECT * FROM main."%s" EXCEPT SELECT * FROM db2."%s"
                ) UNION ALL
                SELECT 'In DB2, not DB1' AS source, * FROM (
                    SELECT * FROM db2."%s" EXCEPT SELECT * FROM main."%s"
                )""",
                            table, table, table, table);

            try (Statement tableStmt = conn.createStatement();
                    ResultSet rs = tableStmt.executeQuery(dataDiffSql)) {
                ResultSetMetaData meta = rs.getMetaData();
                int colCount = meta.getColumnCount();
                boolean tableHasDiff = false;
                while (rs.next()) {
                    if (!tableHasDiff) {
                        System.out.println("Differences in table: " + table);
                        tableHasDiff = true;
                        hasDiff = true;
                    }
                    StringBuilder row = new StringBuilder("[" + rs.getString(1) + "] ");
                    for (int i = 2; i <= colCount; i++) {
                        String difference = rs.getObject(i).toString();
                        if (difference.length() > maxLength) {
                            difference = difference.substring(0, maxLength - 3) + "...";
                        }
                        row.append(meta.getColumnName(i))
                                .append("=")
                                .append(difference)
                                .append(" | ");
                    }
                    System.out.println(row);
                }

            } catch (SQLException e) {
                System.out.println(
                        "Skipped data diff for table '" + table + "' : " + e.getMessage());
            }
        }
        return hasDiff;
    }

    private void normalizeJson(Path databasePath) throws SQLException {
        String url = "jdbc:sqlite:" + databasePath.toString();
        Connection connRead = DriverManager.getConnection(url);
        Connection connWrite = DriverManager.getConnection(url);
        List<String> tableNames = new ArrayList<>();

        String tableQuery =
                """
        SELECT name FROM main.sqlite_master
            WHERE type='table' AND name NOT LIKE 'sqlite_%'
        """;
        try (Statement stmt = connRead.createStatement();
                ResultSet rs = stmt.executeQuery(tableQuery)) {
            while (rs.next()) {
                tableNames.add(rs.getString("name"));
            }
        }

        String columnQuery =
                """
                SELECT * FROM pragma_table_info('%s')
                """;
        for (String tableName : tableNames) {
            if (tableName.equals("dbversion")) {
                continue;
            }
            try (Statement stmt = connRead.createStatement();
                    ResultSet rs = stmt.executeQuery(String.format(columnQuery, tableName))) {
                List<String> setClause = new ArrayList<>();
                List<String> whereClause = new ArrayList<>();
                while (rs.next()) {
                    if (rs.getBoolean("pk")) continue;
                    String type = rs.getString("type").toUpperCase();
                    if (type.contains("TEXT") || type.contains("CHAR") || type.contains("JSON")) {
                        String column = rs.getString("name");
                        setClause.add(
                                String.format(
                                        " %1$s = CASE WHEN json_valid(%1$s) THEN json(%1$s) ELSE %1$s END",
                                        stmt.enquoteIdentifier(column, false)));
                        whereClause.add(
                                String.format(
                                        " (json_valid(%1$s) AND %1$s != json(%1$s))",
                                        stmt.enquoteIdentifier(column, false)));
                    }
                }
                if (!setClause.isEmpty()) {
                    String updateStatement =
                            "UPDATE '"
                                    + tableName
                                    + "' SET "
                                    + String.join(", ", setClause)
                                    + " WHERE "
                                    + String.join(" OR ", whereClause);
                    System.out.println(updateStatement);
                    try (Statement update = connWrite.createStatement(); ) {
                        int rowsUpdated = update.executeUpdate(updateStatement);
                        System.out.println(rowsUpdated + " rows updated in " + tableName);
                    }
                }
            }
        }
    }
    // @Test
    // void appliesStringDefaultsWithoutJsonQuotes() throws Exception {
    //     Path configDir = tempDir.resolve("conf.d");
    //     Path databaseDir = tempDir.resolve("settings");
    //     Files.createDirectories(configDir);
    //     Files.createDirectories(databaseDir);
    //     Files.writeString(
    //             configDir.resolve("photon.json"),
    //             """
    //             {
    //               "user_version": 1,
    //               "tables": [
    //                 {
    //                   "table": "settings",
    //                   "rows": [
    //                     {
    //                       "config_name": "hardwareSettings",
    //                       "contents": {
    //                         "ledBrightnessPercentage": 100
    //                       }
    //                     }
    //                   ]
    //                 }
    //               ]
    //             }
    //             """);

    //     MigrationManager manager =
    //             new MigrationManager(1, "CREATE TABLE settings (config_name TEXT, contents
    // TEXT);");
    //     Path database = databaseDir.resolve("photon.sqlite");
    //     manager.run("jdbc:sqlite:" + database.toAbsolutePath());

    //     try (var connection =
    //                     DriverManager.getConnection("jdbc:sqlite:" + database.toAbsolutePath());
    //             var statement = connection.createStatement();
    //             var result = statement.executeQuery("SELECT config_name, contents FROM
    // settings")) {
    //         assertEquals("hardwareSettings", result.getString("config_name"));
    //         assertEquals("{\"ledBrightnessPercentage\":100}", result.getString("contents"));
    //     }
    // }

    // @Test
    // void doublesRoundTripCorrectly() throws Exception {
    //     Path configDir = tempDir.resolve("conf.d");
    //     Path databaseDir = tempDir.resolve("settings");
    //     Files.createDirectories(configDir);
    //     Files.createDirectories(databaseDir);
    //     Files.writeString(
    //             configDir.resolve("photon.json"),
    //             """
    //             {
    //               "user_version": 1,
    //               "tables": [
    //                 {
    //                   "table": "settings",
    //                   "rows": [
    //                     {
    //                       "config_name": "hardwareSettings",
    //                       "contents": {
    //                         "ledBrightnessPercentage": 100.0
    //                       }
    //                     }
    //                   ]
    //                 }
    //               ]
    //             }
    //             """);

    //     MigrationManager manager =
    //             new MigrationManager(1, "CREATE TABLE settings (config_name TEXT, contents
    // TEXT);");
    //     Path database = databaseDir.resolve("photon.sqlite");
    //     manager.run("jdbc:sqlite:" + database.toAbsolutePath());

    //     try (var connection =
    //                     DriverManager.getConnection("jdbc:sqlite:" + database.toAbsolutePath());
    //             var statement = connection.createStatement();
    //             var result = statement.executeQuery("SELECT config_name, contents FROM
    // settings")) {
    //         assertEquals("hardwareSettings", result.getString("config_name"));
    //         assertEquals("{\"ledBrightnessPercentage\":100.0}", result.getString("contents"));
    //     }
    // }
}
