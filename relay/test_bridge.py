import http.client
import tempfile
import threading
import unittest
import subprocess
from unittest.mock import Mock

from bridge import Handler, Mailbox, Telegram, ThreadingHTTPServer, recipient, transcode


class BridgeTest(unittest.TestCase):
    def test_filters(self):
        msg = dict(chat=dict(type="private",id=101), **{"from":dict(id=101)},
                   video_note=dict(duration=10,file_id="sample"))
        self.assertEqual(recipient(msg,[101,102]),(0,"video","sample"))
        for change in (dict(chat=dict(type="group",id=101)),dict(forward_origin={}),
                       {"from":dict(id=102)},dict(video_note=dict(duration=70,file_id="sample"))):
            self.assertIsNone(recipient({**msg,**change}, [101,102]))
        self.assertIsNone(recipient(msg,[100,103]))

    def test_delivery(self):
        with tempfile.TemporaryDirectory() as root:
            server = ThreadingHTTPServer(("127.0.0.1",0), Handler)
            self.addCleanup(server.server_close)
            server.key = b"local"
            server.bot = Telegram("unused",[101,102])
            server.bot.api = Mock()
            server.box = Mailbox(root+"/db")
            threading.Thread(target=server.serve_forever,daemon=True).start()
            self.addCleanup(server.shutdown)

            def request(path, data=None, key="local"):
                c = http.client.HTTPConnection(*server.server_address,timeout=10)
                c.request("GET" if data is None else "POST",path,data,{"Authorization":"Bearer "+key})
                r = c.getresponse()
                payload = r.read()
                c.close()
                return r,payload

            self.assertEqual(request("/next",key="other")[0].status,401)
            self.assertEqual(request("/check",key="other")[0].status,401)
            server.bot.api.assert_not_called()
            bot = {"is_bot":True}
            mom = {"type":"private", "id":101}
            dad = {"type":"private", "id":102}
            server.bot.api.side_effect = [bot,mom,dad]
            self.assertEqual(request("/check")[0].status,204)
            self.assertEqual([c.args for c in server.bot.api.call_args_list],
                             [("getMe",{}),("getChat",{"chat_id":101}),("getChat",{"chat_id":102})])
            server.bot.api.side_effect = [bot,mom,ValueError("chat")]
            self.assertEqual(request("/check")[0].getheader("X-Parent"),"1")
            server.bot.api.side_effect = [bot,dad]
            self.assertEqual(request("/check")[0].getheader("X-Parent"),"0")
            server.bot.api.side_effect = [ValueError("bot")]
            self.assertEqual(request("/check")[0].status,502)
            server.bot.api = Mock()
            self.assertEqual(request("/out/2/video",b"bad")[0].status,404)
            self.assertEqual(request("/out/1/voice",b"bad")[0].status,502)
            server.bot.api.assert_not_called()
            for kind, field, method in [("video","video_note","sendVideoNote"),("voice","voice","sendVoice")]:
                file = root+"/clip.mp4"
                subprocess.run(["ffmpeg","-v","error","-y","-f","lavfi","-i","testsrc2=s=640x480:d=1",
                                "-f","lavfi","-i","sine=duration=1","-c:v","libx264","-c:a","aac",file],check=True)
                with open(file,"rb") as f:
                    raw=f.read()
                self.assertEqual(request("/out/1/"+kind,raw)[0].status,200)
                args=server.bot.api.call_args.args
                self.assertEqual(args[0],method)
                self.assertIn(b"\r\n102\r\n",args[1])
                server.bot.download=Mock(return_value=transcode(raw,kind,False))
                update={"update_id":9,"message":{"from":{"id":101},"chat":{"id":101,"type":"private"},
                                                field:{"duration":1,"file_id":"clip"}}}
                server.box.receive(server.bot,update)
                r,data=request("/next")
                self.assertEqual((r.status,r.getheader("X-Parent"),r.getheader("X-Kind")),(200,"0",kind))
                self.assertIn(b"ftyp",data[:20])
                self.assertEqual(request("/next")[1],data)
                self.assertEqual(request("/ack/9",b"")[0].status,200)
                self.assertEqual(request("/next")[0].status,204)


if __name__ == "__main__":
    unittest.main()
