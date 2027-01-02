#!/usr/bin/env python3
# /// script
# requires-python = ">=3.12"
# dependencies = []
# ///
import argparse
import json
import sqlite3
from pathlib import Path


def _decode_json(value: object) -> object:
    if not isinstance(value, str):
        return value
    try:
        return json.loads(value)
    except json.JSONDecodeError:
        return value


def export_as_json(
    db: Path, include_schema: bool = False
) -> dict[str, list[dict[str, object]]]:
    """Return all tables in the SQLite database as a JSON-compatible object."""
    data: dict[str, list[dict[str, object]]] = {}
    conn = sqlite3.connect(db)
    cursor = conn.cursor()
    cursor.execute("PRAGMA user_version;")
    user_version = cursor.fetchone()[0]
    data["user_version"] = user_version
    cursor.execute("SELECT name FROM sqlite_master WHERE type='table';")
    tables = cursor.fetchall()
    data["tables"] = []
    for table in tables:
        table_name = table[0]
        if table_name == "dbversion":
            continue
        cursor.execute(f"SELECT * FROM {table_name};")
        rows = cursor.fetchall()
        columns = [description[0] for description in cursor.description]
        table = {}
        table["table"] = table_name
        table["rows"] = [
            {column: _decode_json(value) for column, value in zip(columns, row)}
            for row in rows
        ]
        data["tables"].append(table)
    if include_schema:
        data["schema"] = schema(db)
    conn.close()
    return data


def schema(db: Path):
    """Return the schema of the SQLite database."""
    conn = sqlite3.connect(db)
    cursor = conn.cursor()
    cursor.execute("SELECT name FROM sqlite_master WHERE type='table';")
    tables = cursor.fetchall()
    schema_info = []
    for table in tables:
        table_name = table[0]
        table = {}
        table["table"] = table_name
        table["columns"] = []
        cursor.execute(f"PRAGMA table_info({table_name});")
        rows = cursor.fetchall()
        keys = [description[0] for description in cursor.description]
        for row in rows:
            table["columns"].append({k: r for k, r in zip(keys, row)})
        schema_info.append(table)
    conn.close()
    return schema_info


def main():
    parser = argparse.ArgumentParser()
    parser.description = "Convert a PhotonVision settings database into a formatted JSON representation that can be re-imported by PhotonVision."
    parser.add_argument(
        "db", type=Path, help="Path to the SQLite database to convert to JSON"
    )
    parser.add_argument(
        "-o",
        "--output-dir",
        type=Path,
        default=None,
        help="Output directory for saving `photon.json` (default: print to stdout)",
    )
    parser.add_argument(
        "-s",
        "--include-schema",
        action="store_true",
        default=False,
        help="Include a JSON representation of the SQL table schema (default: false)",
    )
    args = parser.parse_args()

    if not args.db.is_file():
        parser.error(f"Database does not exist: {args.db}")

    data = export_as_json(args.db, args.include_schema)
    if args.output_dir:
        output_file = args.output_dir / "photon.json"
        args.output_dir.mkdir(parents=True, exist_ok=True)
        with open(output_file, "w", encoding="utf-8") as f:
            json.dump(data, f, indent=2)
        print(f"Saved json to: {output_file}")
    else:
        print(json.dumps(export_as_json(args.db), indent=2))


if __name__ == "__main__":
    main()
