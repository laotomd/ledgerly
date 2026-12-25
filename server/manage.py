"""命令行管理工具
  python manage.py create-user zhangsan --name 张三 [--admin]
  python manage.py reset-password zhangsan
  python manage.py list-users
首个管理员账号请用 create-user ... --admin 创建，之后员工可由管理员在网页里添加。
"""
import argparse
import getpass
import sys

import main


def ask_password(arg):
    if arg:
        return arg
    p1 = getpass.getpass("密码（至少 8 位）: ")
    p2 = getpass.getpass("再输入一次: ")
    if p1 != p2:
        sys.exit("两次输入不一致")
    return p1


def cmd_create(a):
    try:
        uid = main.create_user(a.username, a.name or a.username, ask_password(a.password), a.admin)
    except Exception as e:  # noqa
        sys.exit(f"失败: {getattr(e, 'detail', e)}")
    print(f"已创建 {'管理员' if a.admin else '员工'} {a.username} (id={uid})")


def cmd_reset(a):
    pw = ask_password(a.password)
    main.check_password_strength(pw)
    with main.db() as con:
        cur = con.execute("UPDATE users SET pw_hash=? WHERE username=?", (main.hash_password(pw), a.username))
        if not cur.rowcount:
            sys.exit("用户不存在")
        con.execute("DELETE FROM sessions WHERE user_id=(SELECT id FROM users WHERE username=?)", (a.username,))
    print("密码已重置")


def cmd_list(_):
    with main.db() as con:
        for r in con.execute("SELECT id,username,display_name,is_admin,active FROM users ORDER BY id"):
            print(r["id"], r["username"], r["display_name"], "管理员" if r["is_admin"] else "员工", "" if r["active"] else "(已停用)")


p = argparse.ArgumentParser()
sub = p.add_subparsers(required=True)
c = sub.add_parser("create-user"); c.add_argument("username"); c.add_argument("--name"); c.add_argument("--admin", action="store_true"); c.add_argument("--password"); c.set_defaults(f=cmd_create)
r = sub.add_parser("reset-password"); r.add_argument("username"); r.add_argument("--password"); r.set_defaults(f=cmd_reset)
l = sub.add_parser("list-users"); l.set_defaults(f=cmd_list)
a = p.parse_args()
a.f(a)
