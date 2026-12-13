#!/usr/bin/env python3
"""Juiz local para Termux. Uso: python3 server.py"""
import json, os, resource, shutil, subprocess, tempfile, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

MULT = float(os.environ.get("TIME_MULT", "2"))  # o celular é mais lento que o servidor deles
EXTRA = {"python": 0, "cpp": 0, "kotlin": 1.5, "csharp": 3.0}  # partida da JVM / proot
LANGS = {
    "python": ("main.py", None, ["python3", "main.py"]),
    "cpp": ("main.cpp", ["clang++", "-O2", "-std=c++17", "main.cpp", "-o", "main"], ["./main"]),
    "kotlin": ("main.kt", ["kotlinc", "main.kt", "-include-runtime", "-d", "main.jar"], ["java", "-jar", "main.jar"]),
}

def proot(d, cmd):  # C# roda no Ubuntu (proot-distro) com mono
    return ["proot-distro", "login", "ubuntu", "--shared-tmp", "--", "sh", "-c",
            f"cd /tmp/{os.path.basename(d)} && {cmd}"]

def spec(lang, d):
    if lang == "csharp":
        return "main.cs", proot(d, "mcs main.cs -out:main.exe"), proot(d, "mono main.exe")
    return LANGS[lang]

def run(cmd, cwd, inp, tl, lim):
    def pre():
        if lim: resource.setrlimit(resource.RLIMIT_AS, (lim, lim))
    try:
        return "ok", subprocess.run(cmd, cwd=cwd, input=inp, capture_output=True, text=True,
                                    timeout=tl, preexec_fn=pre)
    except subprocess.TimeoutExpired:
        return "tle", None

def judge(req):
    lang, d = req["language"], tempfile.mkdtemp()
    try:
        fname, comp, run_cmd = spec(lang, d)
        open(os.path.join(d, fname), "w").write(req["code"])
        if comp:
            r = subprocess.run(comp, cwd=d, capture_output=True, text=True, timeout=240)
            if r.returncode: return "Compilation Error", (r.stderr or r.stdout)[:800]
        tl = req["timeLimit"] * MULT + EXTRA[lang]
        lim = req["memoryMb"] * 2**20 if lang in ("python", "cpp") else None  # JVM/.NET: só tempo
        pe = False
        for i, t in enumerate(req["tests"], 1):
            st, r = run(run_cmd, d, t["input"], tl, lim)
            if st == "tle": return "Time Limit Exceeded", f"Caso {i}: > {tl:.1f}s"
            if r.returncode: return "Runtime Error", f"Caso {i}: {r.stderr[-500:]}"
            got = r.stdout.replace("\r\n", "\n").rstrip("\n")
            exp = t["output"].replace("\r\n", "\n").rstrip("\n")
            if got != exp:
                if "".join(got.split()) == "".join(exp.split()): pe = True
                else: return "Wrong Answer", f"Caso {i}\nesperado: {exp[:200]}\nobtido: {got[:200]}"
        return ("Presentation Error", "Só espaços/quebras diferem") if pe else ("Accepted", "")
    except Exception as e:
        return "Erro do juiz", str(e)
    finally:
        shutil.rmtree(d, ignore_errors=True)

class H(BaseHTTPRequestHandler):
    def do_POST(self):
        req = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        v, d = judge(req)
        out = json.dumps({"verdict": v, "detail": d}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(out)))
        self.end_headers(); self.wfile.write(out)

print("Juiz em http://127.0.0.1:8080")
ThreadingHTTPServer(("127.0.0.1", 8080), H).serve_forever()
server.py
#!/usr/bin/env python3
"""Juiz local para Termux. Uso: python3 server.py"""
import json, os, resource, shutil, subprocess, tempfile, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

MULT = float(os.environ.get("TIME_MULT", "2"))  # o celular é mais lento que o servidor deles
EXTRA = {"python": 0, "cpp": 0, "kotlin": 1.5, "csharp": 3.0}  # partida da JVM / proot
LANGS = {
    "python": ("main.py", None, ["python3", "main.py"]),
    "cpp": ("main.cpp", ["clang++", "-O2", "-std=c++17", "main.cpp", "-o", "main"], ["./main"]),
    "kotlin": ("main.kt", ["kotlinc", "main.kt", "-include-runtime", "-d", "main.jar"], ["java", "-jar", "main.jar"]),
}

def proot(d, cmd):  # C# roda no Ubuntu (proot-distro) com mono
    return ["proot-distro", "login", "ubuntu", "--shared-tmp", "--", "sh", "-c",
            f"cd /tmp/{os.path.basename(d)} && {cmd}"]

def spec(lang, d):
    if lang == "csharp":
        return "main.cs", proot(d, "mcs main.cs -out:main.exe"), proot(d, "mono main.exe")
    return LANGS[lang]

def run(cmd, cwd, inp, tl, lim):
    def pre():
        if lim: resource.setrlimit(resource.RLIMIT_AS, (lim, lim))
    try:
        return "ok", subprocess.run(cmd, cwd=cwd, input=inp, capture_output=True, text=True,
                                    timeout=tl, preexec_fn=pre)
    except subprocess.TimeoutExpired:
        return "tle", None

def judge(req):
    lang, d = req["language"], tempfile.mkdtemp()
    try:
        fname, comp, run_cmd = spec(lang, d)
        open(os.path.join(d, fname), "w").write(req["code"])
        if comp:
            r = subprocess.run(comp, cwd=d, capture_output=True, text=True, timeout=240)
            if r.returncode: return "Compilation Error", (r.stderr or r.stdout)[:800]
        tl = req["timeLimit"] * MULT + EXTRA[lang]
        lim = req["memoryMb"] * 2**20 if lang in ("python", "cpp") else None  # JVM/.NET: só tempo
        pe = False
        for i, t in enumerate(req["tests"], 1):
            st, r = run(run_cmd, d, t["input"], tl, lim)
            if st == "tle": return "Time Limit Exceeded", f"Caso {i}: > {tl:.1f}s"
            if r.returncode: return "Runtime Error", f"Caso {i}: {r.stderr[-500:]}"
            got = r.stdout.replace("\r\n", "\n").rstrip("\n")
            exp = t["output"].replace("\r\n", "\n").rstrip("\n")
            if got != exp:
                if "".join(got.split()) == "".join(exp.split()): pe = True
                else: return "Wrong Answer", f"Caso {i}\nesperado: {exp[:200]}\nobtido: {got[:200]}"
        return ("Presentation Error", "Só espaços/quebras diferem") if pe else ("Accepted", "")
    except Exception as e:
        return "Erro do juiz", str(e)
    finally:
        shutil.rmtree(d, ignore_errors=True)

class H(BaseHTTPRequestHandler):
    def do_POST(self):
        req = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        v, d = judge(req)
        out = json.dumps({"verdict": v, "detail": d}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(out)))
        self.end_headers(); self.wfile.write(out)

print("Juiz em http://127.0.0.1:8080")
ThreadingHTTPServer(("127.0.0.1", 8080), H).serve_forever()
 
