"""在内存 SQLite 上验证 Room 生成的升级语句、历史窗口及外键行为。先执行 :app:kspOssDebugKotlin。"""
from pathlib import Path
import json
import re
import sqlite3


def check():
    app = Path(__file__).resolve().parents[1] / "app"
    schema = app / "schemas/io.nekohasekai.sagernet.database.SagerDatabase"
    generated = app / "build/generated/ksp/ossDebug/kotlin/io/nekohasekai/sagernet/database"
    migration = (generated / "SagerDatabase_AutoMigration_6_7_Impl.kt").read_text(encoding="utf8")
    dao = (app / "src/main/java/io/nekohasekai/sagernet/database/SubscriptionState.kt").read_text(encoding="utf8")
    limit = int(re.search(r"HISTORY_LIMIT = (\d+)", dao)[1])
    assert limit == 50
    trim = re.search(r'@Query\("""(.*?)"""\)\s+fun trim', dao, re.S)[1]
    db = sqlite3.connect(":memory:")
    db.execute("PRAGMA foreign_keys = ON")
    for entity in json.loads((schema / "6.json").read_text(encoding="utf8"))["database"]["entities"]:
        for item in [entity] + entity.get("indices", []):
            db.execute(item["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
    for group in (1, 2):
        db.execute("INSERT INTO proxy_groups VALUES (?, ?, 0, 'example', 1, NULL, 0, 0, -1, -1)", (group, group))
    before = db.execute("SELECT * FROM proxy_groups ORDER BY id").fetchall()
    for sql in re.findall(r'connection.execSQL\("([^"]+)"\)', migration):
        db.execute(sql)
    assert db.execute("SELECT * FROM proxy_groups ORDER BY id").fetchall() == before
    assert set(row[1] for row in db.execute("PRAGMA table_info(subscription_events)")) == {
        "id", "groupId", "time", "outcome", "added", "changed", "removed", "original", "reordered", "lastSuccess"
    }
    for group in (1, 2):
        db.execute("INSERT INTO subscription_undo VALUES (?, 'a', 1, 1, 1, 0, NULL, NULL, NULL, X'01')", (group,))
        db.execute("INSERT INTO subscription_undo_profiles VALUES (?, 1, X'01')", (group,))
    for time in range(1, 61):
        for group in (1, 2):
            db.execute("INSERT INTO subscription_events VALUES (NULL, ?, ?, 'SUCCESS', 0, 0, 0, 1, 0, ?)",
                       (group, time, time))
            db.execute(trim, dict(groupId=group, limit=limit))
    db.commit()

    def times(group):
        return [r[0] for r in db.execute("SELECT time FROM subscription_events WHERE groupId=? ORDER BY id", (group,))]

    assert times(1) == times(2) == list(range(11, 61))
    db.execute("DELETE FROM subscription_events WHERE groupId=1")
    assert not times(1) and len(times(2)) == limit
    assert db.execute("SELECT COUNT(*) FROM subscription_undo_profiles").fetchone()[0] == 2
    db.execute("DELETE FROM subscription_undo WHERE groupId=1")
    assert db.execute("SELECT groupId FROM subscription_undo_profiles").fetchall() == [(2,)]
    db.commit()
    db.execute("DELETE FROM proxy_groups WHERE id=2")
    assert not times(2)
    assert not db.execute("SELECT * FROM subscription_undo_profiles").fetchall()
    db.rollback()
    assert len(times(2)) == limit
    assert db.execute("SELECT groupId FROM subscription_undo_profiles").fetchall() == [(2,)]
    db.execute("DELETE FROM proxy_groups")
    assert not db.execute("SELECT * FROM subscription_undo").fetchall()
    assert not db.execute("PRAGMA foreign_key_check").fetchall()
    db.close()
    print("通过 Room 6 → 7、两组各 60 条写入、保留最近 50 条、分组清空、级联删除与回滚验证。")


if __name__ == "__main__":
    check()
