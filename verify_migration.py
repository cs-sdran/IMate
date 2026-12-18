"""Run the exact production Room migration SQL against the exported v1 schema.

This is a host SQLite regression check, not a replacement for the Android Room
MigrationTestHelper test in app/src/androidTest.
"""
import json
from pathlib import Path
import re
import sqlite3

ROOT = Path(__file__).resolve().parent
SCHEMAS = ROOT / "app/schemas/com.imate.recite.core.data.local.AppDatabase"
MIGRATIONS = ROOT / "app/src/main/java/com/imate/recite/core/data/local/Migrations.kt"


def schema(version):
    return json.loads((SCHEMAS / f"{version}.json").read_text(encoding="utf-8"))["database"]["entities"]


def create_db(version):
    db = sqlite3.connect(":memory:")
    db.execute("PRAGMA foreign_keys=ON")
    for entity in schema(version):
        table = entity["tableName"]
        db.execute(entity["createSql"].replace("${TABLE_NAME}", table))
        for index in entity.get("indices", []):
            db.execute(index["createSql"].replace("${TABLE_NAME}", table))
    return db


def structure(db, table):
    columns = sorted(db.execute(f'PRAGMA table_info("{table}")').fetchall(), key=lambda row: row[1])
    # Ignore physical ordinal; Room identifies columns by their names.
    columns = [column[1:] for column in columns]
    indexes = []
    for _, name, unique, origin, partial in db.execute(f'PRAGMA index_list("{table}")'):
        if origin == "c":
            indexes.append((name, unique, partial, tuple(r[2] for r in db.execute(f'PRAGMA index_info("{name}")'))))
    return columns, sorted(indexes), sorted(db.execute(f'PRAGMA foreign_key_list("{table}")').fetchall())


def main():
    old = create_db(1)
    old.execute("INSERT INTO Category VALUES('cat','Redis','redis',0,1,1)")
    old.execute("INSERT INTO Question VALUES('q','cat','缓存一致性','旧答案','MASTERED',1,1,'hash',1,2,3,4,4)")
    old.execute("INSERT INTO DocumentSource VALUES('doc','旧资料.pdf','hash','application/pdf',1,NULL,1,NULL)")
    old.execute("INSERT INTO QuestionSource VALUES('source','q','doc','旧资料.pdf','hash','第1页','原文',1,1)")
    old.execute("INSERT INTO ImportJob VALUES('job','doc','legacy','REVIEW',1,NULL,'',0,1,1,NULL)")
    old.execute("INSERT INTO ParseDraft VALUES('draft','job',NULL,'Redis','未审核题',NULL,NULL,'[]','[]','ACTIVE',0,0,NULL,NULL,NULL)")
    old.execute("INSERT INTO ImportChunk VALUES('chunk','job',0,0,1,0,'ref','key','SUCCESS',1,'{}',NULL)")
    old.execute("INSERT INTO ParseCache VALUES('key','{}',1,1)")
    old.execute("INSERT INTO ApiUsage VALUES('usage','job','chunk','deepseek-flash','SUCCESS',1,1,0.01,'v1',1)")
    old_session = '{"id":"legacy","categoryId":"cat","mode":"ORDERED","originalIds":["q"],"activeIds":[],"cursor":0,"state":"COMPLETED"}'
    old.execute("INSERT INTO StudySession VALUES(1,?)", (old_session,))
    old.commit()
    snapshots = {}
    for entity in schema(1):
        name = entity["tableName"]
        columns = ",".join('"' + field["columnName"] + '"' for field in entity["fields"])
        snapshots[name] = (columns, old.execute(f'SELECT {columns} FROM "{name}"').fetchall())

    text = MIGRATIONS.read_text(encoding="utf-8")
    statements = [multi or single for multi, single in re.findall(r'db\.execSQL\((?:"""(.*?)"""|"([^"]*)")\)', text, re.DOTALL)]
    assert len(statements) == 13, f"Unexpected migration statement count: {len(statements)}"
    with old:
        for statement in statements:
            old.execute(statement)
    for table, (columns, values) in snapshots.items():
        assert old.execute(f'SELECT {columns} FROM "{table}"').fetchall() == values, f"Data changed: {table}"
    expected = create_db(2)
    for entity in schema(2):
        table = entity["tableName"]
        assert structure(old, table) == structure(expected, table), f"Schema mismatch: {table}\n{structure(old, table)}\n{structure(expected, table)}"
    assert old.execute("PRAGMA foreign_key_check").fetchall() == []
    assert old.execute("SELECT kind FROM Category WHERE id='cat'").fetchone() == ("GENERAL_CATEGORY",)
    assert old.execute("SELECT importMode,targetBankId FROM ImportJob WHERE id='job'").fetchone() == ("GENERAL", None)
    old.execute("INSERT INTO Category VALUES('project','Redis','redis',0,1,1,'PROJECT')")
    try:
        old.execute("INSERT INTO Category VALUES('duplicate','Redis','redis',0,1,1,'PROJECT')")
    except sqlite3.IntegrityError:
        pass
    else:
        raise AssertionError("Same-type duplicate name accepted")
    old.execute("INSERT INTO Question VALUES('p','project','缓存一致性','项目答案','NOT_STARTED',0,0,'hash',1,1,NULL,NULL,NULL)")
    assert old.execute("SELECT q.id FROM Question q JOIN Category c ON q.categoryId=c.id WHERE c.kind='GENERAL_CATEGORY'").fetchall() == [("q",)]
    assert old.execute("SELECT q.id FROM Question q JOIN Category c ON q.categoryId=c.id WHERE c.kind='PROJECT' AND c.id='project'").fetchall() == [("p",)]
    print("PASS: v1 data, all tables, identity, state, source, job, draft, cache, usage and session retained")
    print("PASS: migrated table definitions, indexes and foreign keys match exported v2 schema")
    print("PASS: cross-kind same-name and question isolation; same-kind duplicate name rejected")


if __name__ == "__main__":
    main()
