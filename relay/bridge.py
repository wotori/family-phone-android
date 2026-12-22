"""Single-family development relay. Listen only on loopback behind a VPN HTTPS proxy."""
import hmac
import json
import os
from pathlib import Path
import re
import secrets
import sqlite3
import subprocess
import tempfile
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlencode
from urllib.request import Request, urlopen

LIMIT = 12_000_000


def transcode(data, kind, incoming):
    movie = kind == "video"
    ext = "mp4" if movie else ("m4a" if incoming else "ogg")
    with tempfile.TemporaryDirectory() as work:
        source = Path(work, "input")
        source.write_bytes(data)
        output = Path(work, "output." + ext)
        cmd = ["ffmpeg", "-nostdin", "-v", "error", "-protocol_whitelist", "file",
               "-f", "mov" if movie or not incoming else "ogg", "-i", str(source),
               "-t", "60" if incoming else "20", "-threads", "2", "-map", "0:a:0", "-ac", "1"]
        if movie:
            cmd += ["-map", "0:v:0", "-vf", "scale=384:384:force_original_aspect_ratio=increase,"
                    "crop=384:384,setsar=1,fps=20", "-pix_fmt", "yuv420p", "-c:v", "libx264",
                    "-preset", "veryfast", "-maxrate", "900k", "-bufsize", "1800k",
                    "-movflags", "+faststart"]
        if ext == "ogg":
            cmd += ["-c:a", "libopus", "-b:a", "24k"]
        else:
            cmd += ["-c:a", "aac", "-b:a", "64k"]
        subprocess.run(cmd + [str(output)], timeout=35, check=True, stderr=subprocess.DEVNULL)
        result = output.read_bytes()
        if not 0 < len(result) <= LIMIT:
            raise ValueError("invalid output")
        return result


def recipient(message, parents):
    chat = message.get("chat", {})
    user = message.get("from", {})
    if (chat.get("type") != "private" or user.get("is_bot") or
            chat.get("id") != user.get("id") or chat.get("id") not in parents or
            "forward_origin" in message or "via_bot" in message):
        return None
    for field, kind in (("voice", "voice"), ("video_note", "video")):
        media = message.get(field, {})
        if media.get("file_id") and 0 < media.get("duration", 0) <= 60 and media.get("file_size", 0) <= LIMIT:
            return parents.index(chat["id"]), kind, media["file_id"]


class Telegram:
    def __init__(self, token, parents):
        self.base = "https://api.telegram.org/bot" + token + "/"
        self.token = token
        self.parents = parents

    def api(self, method, payload, content_type="application/x-www-form-urlencoded"):
        if isinstance(payload, dict):
            payload = urlencode(payload).encode()
        req = Request(self.base + method, payload, {"Content-Type": content_type})
        with urlopen(req, timeout=30) as r:
            obj = json.load(r)
            if not obj["ok"]:
                raise ValueError("telegram")
            return obj["result"]

    def check(self):
        # Check the bot and both destinations without sending a test message.
        if not self.api("getMe", {}).get("is_bot"):
            raise ValueError("bot")
        for index, expected in enumerate(self.parents):
            try:
                chat = self.api("getChat", {"chat_id": expected})
                if chat.get("type") != "private" or chat.get("id") != expected:
                    return index
            except Exception:
                return index
        return None

    def send(self, parent, kind, raw):
        data = transcode(raw, kind, False)
        boundary = secrets.token_hex(24)
        field, filename, mime, method = (
            ("video_note", "note.mp4", "video/mp4", "sendVideoNote") if kind == "video"
            else ("voice", "note.ogg", "audio/ogg", "sendVoice"))
        head = (f'--{boundary}\r\nContent-Disposition: form-data; name="chat_id"\r\n\r\n'
                f'{self.parents[parent]}\r\n--{boundary}\r\nContent-Disposition: form-data; '
                f'name="{field}"; filename="{filename}"\r\nContent-Type: {mime}\r\n\r\n')
        self.api(method, head.encode() + data + f"\r\n--{boundary}--\r\n".encode(),
                 "multipart/form-data; boundary=" + boundary)

    def download(self, file_id):
        info = self.api("getFile", {"file_id": file_id})
        url = "https://api.telegram.org/file/bot" + self.token + "/" + info["file_path"]
        with urlopen(url, timeout=20) as r:
            data = r.read(LIMIT + 1)
        if len(data) > LIMIT:
            raise ValueError("size")
        return data


class Mailbox:
    def __init__(self, path):
        self.path = path
        with sqlite3.connect(path) as db:
            db.execute("CREATE TABLE IF NOT EXISTS notes(id INTEGER PRIMARY KEY, parent, kind, data, ts)")
            db.execute("CREATE TABLE IF NOT EXISTS cursor(id INTEGER PRIMARY KEY, offset)")
            db.execute("INSERT OR IGNORE INTO cursor VALUES(1,0)")
            db.execute("PRAGMA secure_delete=ON")

    def first(self):
        with sqlite3.connect(self.path) as db:
            db.execute("DELETE FROM notes WHERE ts < ?", (time.time()-86400,))
            return db.execute("SELECT id,parent,kind,data FROM notes ORDER BY id LIMIT 1").fetchone()

    def ack(self, uid):
        with sqlite3.connect(self.path) as db:
            db.execute("PRAGMA secure_delete=ON")
            db.execute("DELETE FROM notes WHERE id=?", (uid,))

    def receive(self, bot, update):
        uid = update["update_id"]
        selected = recipient(update.get("message", {}), bot.parents)
        if selected:
            parent, kind, fid = selected
            raw = bot.download(fid)
            try:
                blob = transcode(raw, kind, True)
            except (subprocess.SubprocessError, ValueError):
                print("Skipped unsupported media", flush=True)
                blob = None
        with sqlite3.connect(self.path) as db:
            if selected and blob:
                db.execute("INSERT OR IGNORE INTO notes VALUES(?,?,?,?,?)",
                           (uid,parent,kind,blob,time.time()))
            db.execute("UPDATE cursor SET offset=? WHERE id=1", (uid+1,))

    def listen(self, bot):
        while True:
            try:
                self.first()
                with sqlite3.connect(self.path) as db:
                    offset = db.execute("SELECT offset FROM cursor").fetchone()[0]
                for update in bot.api("getUpdates", {"offset":offset, "timeout":15,
                                                     "allowed_updates":'["message"]'}):
                    self.receive(bot, update)
            except Exception:
                print("Telegram unavailable, retrying", flush=True)
                time.sleep(10)


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def reply(self, code, data=b"", **headers):
        self.send_response(code)
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(data)))
        for key, value in headers.items():
            self.send_header("X-" + key, str(value))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        self.connection.settimeout(30)
        if not hmac.compare_digest(self.headers.get("Authorization","").encode(),
                                   b"Bearer " + self.server.key):
            return self.reply(401)
        if self.command == "GET" and self.path == "/check":
            try:
                failed = self.server.bot.check()
            except Exception:
                return self.reply(502)
            if failed is not None:
                return self.reply(502, Parent=failed)
            return self.reply(204)
        box = self.server.box
        if self.command == "GET" and self.path == "/next":
            note = box.first()
            if not note:
                return self.reply(204)
            uid, parent, kind, data = note
            return self.reply(200, data, Parent=parent, Kind=kind, Id=uid)
        ack = re.fullmatch(r"/ack/([0-9]{1,15})", self.path)
        if self.command == "POST" and ack:
            box.ack(int(ack[1]))
            return self.reply(200)
        to = re.fullmatch(r"/out/([01])/(video|voice)", self.path)
        if self.command != "POST" or not to:
            return self.reply(404)
        try:
            length = int(self.headers.get("Content-Length","0"))
            if not 0 < length <= LIMIT:
                return self.reply(413)
            buf = self.rfile.read(length)
            if len(buf) != length:
                return self.reply(400)
            self.server.bot.send(int(to[1]),to[2],buf)
        except Exception:
            return self.reply(502)
        self.reply(200)

    do_POST = do_GET


if __name__ == "__main__":
    os.umask(0o077)
    parents = [int(os.environ[n]) for n in ("MOM_ID","DAD_ID")]
    key = os.environ["DEVICE_KEY"]
    if min(parents)<=0 or parents[0]==parents[1] or not re.fullmatch("[0-9a-f]{64}",key):
        raise SystemExit("Bad parent IDs or device key")
    server = ThreadingHTTPServer(("127.0.0.1", 8787),Handler)
    server.key = key.encode()
    server.bot = Telegram(os.environ["BOT_TOKEN"],parents)
    server.box = Mailbox("notes.sqlite")
    threading.Thread(target=server.box.listen, args=(server.bot,),daemon=True).start()
    server.serve_forever()
