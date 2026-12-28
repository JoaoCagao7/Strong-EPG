"""Drive the stock GitHub runner Chrome with a disposable local transfer."""
from pathlib import Path
import json, subprocess, tempfile, time, urllib.request

def call(path, data=None):
    payload = None if data is None else json.dumps(data).encode()
    req = urllib.request.Request("http://127.0.0.1:9515/"+path, data=payload,
                                 headers={"Content-Type":"application/json"})
    with urllib.request.urlopen(req,timeout=15) as resp:
        return json.load(resp)["value"]

with tempfile.TemporaryDirectory() as directory:
    subprocess.run(["javac","-d",directory,"preview-v1/LocalTransfer.java","preview-v1/tests/phone/Send.java"],check=True)
    driver = subprocess.Popen(["chromedriver","--port=9515"])
    sender = None
    try:
        for _ in range(60):
            try:
                if call("status")["ready"]:
                    break
            except OSError:
                time.sleep(.1)
        options={"args":["--headless=new","--window-size=390,844"],
                 "prefs":{"download.default_directory":directory,"download.prompt_for_download":False}}
        session=call("session",{"capabilities":{"alwaysMatch":{"browserName":"chrome","goog:chromeOptions":options}}})
        prefix="session/"+session["sessionId"]+"/"
        sender=subprocess.Popen(["java","-cp",directory,"net.streamnova.tv.Send"],stdout=subprocess.PIPE,text=True)
        call(prefix+"url",{"url":sender.stdout.readline().strip()})
        elem=call(prefix+"element",{"using":"css selector","value":"button"})
        call(prefix+"element/"+next(iter(elem.values()))+"/click",{})
        out=Path(directory,"StreamNova-catalogue.txt")
        for _ in range(100):
            if out.is_file():break
            time.sleep(.1)
        assert out.read_bytes()==b"catalogue record\n"*20000
        assert sender.stdout.readline().strip()=="sent=true"
        print("PASS browser download and byte comparison")
    finally:
        if sender: sender.terminate()
        driver.terminate()
