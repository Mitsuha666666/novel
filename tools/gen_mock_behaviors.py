"""生成推荐模块的模拟行为数据（本地演示用，不用于生产）。"""
import random
import subprocess
from collections import defaultdict
from pathlib import Path

random.seed(20261106)

BASE = Path(__file__).resolve().parents[1]
USERS = 300
USER_START = 1000
BCRYPT = "$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi"


def query(sql):
    out = subprocess.check_output(
        ["docker", "exec", "novel-mysql", "mysql", "-uroot", "-ptest123456", "-N", "-B", "-e", sql],
        text=True, encoding="utf-8")
    return [line.split("\t") for line in out.strip().splitlines() if line]


books_by_cat = defaultdict(list)
for bid, cat in query("select id, cat_id from novel_plus.book where status = 1"):
    books_by_cat[int(cat)].append(int(bid))
cats = list(books_by_cat.keys())
all_books = [b for c in cats for b in books_by_cat[c]]

lines = [
    "SET NAMES utf8mb4;",
    "USE novel_plus;",
    f"DELETE FROM user_read_history WHERE user_id BETWEEN {USER_START} AND {USER_START + USERS - 1};",
    f"DELETE FROM user_bookshelf WHERE user_id BETWEEN {USER_START} AND {USER_START + USERS - 1};",
    f"DELETE FROM book_comment WHERE create_user_id BETWEEN {USER_START} AND {USER_START + USERS - 1};",
    f"DELETE FROM user WHERE id BETWEEN {USER_START} AND {USER_START + USERS - 1};",
    "",
]
read_total = shelf_total = comment_total = 0

for uid in range(USER_START, USER_START + USERS):
    lines.append(
        f"INSERT INTO user(id,username,password,nick_name,status,account_balance,create_time,update_time) "
        f"VALUES ({uid},'mock_{uid}','{BCRYPT}','书友{uid}',0,0,NOW(),NOW());")

    chosen_cats = random.sample(cats, random.choice([1, 1, 2]))
    pool = [b for c in chosen_cats for b in books_by_cat[c]]
    picked = set()
    target = random.randint(15, 30)
    while len(picked) < target and len(picked) < len(pool):
        picked.add(random.choice(all_books) if random.random() < 0.15 else random.choice(pool))
    picked = list(picked)

    for bid in picked:
        days = random.randint(1, 90)
        lines.append(
            f"INSERT INTO user_read_history(user_id,book_id,create_time,update_time) "
            f"VALUES ({uid},{bid},DATE_SUB(NOW(), INTERVAL {days} DAY),NOW());")
        read_total += 1

    for bid in random.sample(picked, min(3, len(picked))):
        days = random.randint(1, 90)
        lines.append(
            f"INSERT INTO user_bookshelf(user_id,book_id,create_time,update_time) "
            f"VALUES ({uid},{bid},DATE_SUB(NOW(), INTERVAL {days} DAY),NOW());")
        shelf_total += 1

    if random.random() < 0.15:
        for bid in random.sample(picked, min(2, len(picked))):
            days = random.randint(1, 90)
            lines.append(
                f"INSERT INTO book_comment(book_id,comment_content,reply_count,audit_status,create_time,create_user_id) "
                f"VALUES ({bid},'这本书节奏不错，推荐。',0,0,DATE_SUB(NOW(), INTERVAL {days} DAY),{uid});")
            comment_total += 1

(BASE / "doc/sql/recommend_mock_data.sql").write_text("\n".join(lines) + "\n", encoding="utf-8")
print(f"users={USERS} read={read_total} shelf={shelf_total} comment={comment_total}")
