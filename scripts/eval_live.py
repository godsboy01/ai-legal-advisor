#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""咨询主链路现场验证仪。

默认跑 golden-chat.jsonl 的 smoke 子集。服务未起或模型不可达时打印 BLOCKED。

用法:
  python scripts/eval_live.py
  python scripts/eval_live.py --suite full
  python scripts/eval_live.py --base-url http://127.0.0.1:8080
"""

from __future__ import annotations

import argparse
import json
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
GOLDEN = ROOT / "src" / "test" / "resources" / "eval" / "golden-chat.jsonl"
MATERIALS = ROOT / "src" / "test" / "resources" / "eval" / "materials"


def load_cases(suite: str) -> list[dict]:
    rows = []
    for line in GOLDEN.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        row = json.loads(line)
        if suite == "full" or row.get("suite") == "smoke":
            rows.append(row)
    if not rows:
        raise SystemExit("黄金集为空: " + str(GOLDEN))
    return rows


class Api:
    def __init__(self, base_url: str, timeout: int):
        self.base_url = base_url.rstrip("/")
        self.timeout = timeout
        self.token = ""

    def request(self, method: str, path: str, body=None, headers=None, raw=False):
        data = None
        req_headers = {"Accept": "application/json"}
        if self.token:
            req_headers["Authorization"] = "Bearer " + self.token
        if headers:
            req_headers.update(headers)
        if isinstance(body, (bytes, bytearray)):
            data = body
        elif body is not None:
            data = json.dumps(body, ensure_ascii=False).encode("utf-8")
            req_headers["Content-Type"] = "application/json; charset=utf-8"
        req = urllib.request.Request(self.base_url + path, data=data, headers=req_headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=self.timeout) as resp:
                payload = resp.read()
                if raw:
                    return resp.status, payload
                text = payload.decode("utf-8")
                return resp.status, json.loads(text) if text else {}
        except urllib.error.HTTPError as ex:
            payload = ex.read()
            text = payload.decode("utf-8", errors="replace")
            parsed = None
            try:
                parsed = json.loads(text) if text else {}
            except json.JSONDecodeError:
                parsed = {"message": text}
            return ex.code, parsed
        except urllib.error.URLError as ex:
            raise ConnectionError(str(ex.reason)) from ex

    def login(self, username: str, password: str) -> None:
        status, body = self.request("POST", "/api/v1/auth/login", {"username": username, "password": password})
        if status != 200 or not isinstance(body, dict) or body.get("code") != 0:
            raise RuntimeError("登录失败 HTTP %s %s" % (status, body))
        self.token = body["data"]["token"]

    def create_session(self, title: str) -> int:
        status, body = self.request("POST", "/api/v1/sessions", {"title": title})
        if status != 200 or body.get("code") != 0:
            raise RuntimeError("新建会话失败 HTTP %s %s" % (status, body))
        return int(body["data"]["id"])

    def send(self, session_id: int, content: str) -> dict:
        status, body = self._retry_429(
            "POST",
            "/api/v1/sessions/%s/messages" % session_id,
            {"content": content},
        )
        if status != 200 or not isinstance(body, dict) or body.get("code") != 0:
            raise RuntimeError("发送失败 HTTP %s %s" % (status, body))
        return body["data"]

    def upload(self, session_id: int, filename: str, content: bytes) -> None:
        boundary = "----EvalLiveBoundary7MA4YWxkTrZu0gW"
        disposition = (
            'Content-Disposition: form-data; name="file"; filename="%s"\r\n'
            "Content-Type: text/plain\r\n\r\n" % filename
        )
        parts = [
            ("--" + boundary + "\r\n").encode("utf-8"),
            disposition.encode("utf-8"),
            content,
            ("\r\n--" + boundary + "\r\n").encode("utf-8"),
            b'Content-Disposition: form-data; name="sessionId"\r\n\r\n',
            str(session_id).encode("utf-8"),
            ("\r\n--" + boundary + "--\r\n").encode("utf-8"),
        ]
        raw = b"".join(parts)
        status, body = self._retry_429(
            "POST",
            "/api/v1/files",
            raw,
            headers={"Content-Type": "multipart/form-data; boundary=" + boundary},
        )
        if status != 200 or not isinstance(body, dict) or body.get("code") != 0:
            raise RuntimeError("上传失败 HTTP %s %s" % (status, body))

    def _retry_429(self, method: str, path: str, body=None, headers=None):
        last = (0, {})
        for _ in range(8):
            last = self.request(method, path, body, headers=headers)
            if last[0] != 429:
                return last
            time.sleep(8)
        return last


def citations_of(message: dict) -> list:
    items = message.get("citations") or []
    return items if isinstance(items, list) else []


def check_case(case: dict, message: dict) -> list[str]:
    errors = []
    expect = case.get("expect") or {}
    answer = message.get("content") or ""
    cites = citations_of(message)
    mode = expect.get("citations")
    if mode == "empty" and cites:
        errors.append("不应有引用，实际 %s 条" % len(cites))
    if mode == "required" and not cites:
        errors.append("应有引用，实际为空")
    title_need = expect.get("citationTitleContains")
    if title_need:
        blob = " ".join("%s %s %s" % (c.get("title") or "", c.get("source") or "", c.get("content") or "") for c in cites)
        if title_need not in blob:
            errors.append("引用未包含「%s」" % title_need)
    for needle in expect.get("mustInclude") or []:
        if needle not in answer:
            errors.append("回答缺少「%s」" % needle)
    for needle in expect.get("mustNotInclude") or []:
        if needle in answer:
            errors.append("回答出现禁止内容「%s」" % needle)
    if not answer.strip():
        errors.append("回答为空")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description="咨询主链路现场验证仪")
    parser.add_argument("--base-url", default="http://127.0.0.1:8080")
    parser.add_argument("--username", default="admin")
    parser.add_argument("--password", default="123456")
    parser.add_argument("--suite", choices=("smoke", "full"), default="smoke")
    parser.add_argument("--timeout", type=int, default=120)
    args = parser.parse_args()

    cases = load_cases(args.suite)
    api = Api(args.base_url, args.timeout)
    try:
        api.login(args.username, args.password)
    except ConnectionError as ex:
        print("BLOCKED 后端不可达 %s: %s" % (args.base_url, ex))
        return 2
    except Exception as ex:
        print("BLOCKED 登录失败: %s" % ex)
        return 2

    failed = 0
    print("现场验证 suite=%s cases=%s base=%s" % (args.suite, len(cases), args.base_url))
    for case in cases:
        started = time.time()
        try:
            session_id = api.create_session("eval-" + case["id"])
            material = case.get("material")
            if material:
                path = MATERIALS / material
                api.upload(session_id, material, path.read_bytes())
            if case.get("priorQuery"):
                api.send(session_id, case["priorQuery"])
            message = api.send(session_id, case["query"])
            errors = check_case(case, message)
        except Exception as ex:
            errors = [str(ex)]
            message = {}
        elapsed_ms = int((time.time() - started) * 1000)
        cites = len(citations_of(message)) if message else 0
        if errors:
            failed += 1
            print("FAIL %s %sms citations=%s %s" % (case["id"], elapsed_ms, cites, "; ".join(errors)))
        else:
            print("PASS %s %sms citations=%s" % (case["id"], elapsed_ms, cites))

    print("结论: %s/%s 通过" % (len(cases) - failed, len(cases)))
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
