"""Run inside a disposable Forge 47.3.0 server install with PocketPages in mods/.
Loads the mods only. Does not start a game server, join a world or change eula.txt.
"""
import os
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parent
args_file = "win_args.txt" if os.name == "nt" else "unix_args.txt"
args = Path("libraries/net/minecraftforge/forge/1.20.1-47.3.0", args_file)
launch = "cpw.mods.bootstraplauncher.BootstrapLauncher"
with tempfile.TemporaryDirectory(dir=".") as tmp:
    out = Path(tmp)
    subprocess.run(["javac", "--release", "17", "-d", str(out),
                    str(root / "ServerLoadTest.java")], check=True)
    text = args.read_text(encoding="utf-8")
    if text.count(launch) != 1:
        raise ValueError("Expected a Forge 47.3.0 server argument file")
    probe = out / "probe.args"
    probe.write_text(text.replace(launch, f"-cp {out.name}\nServerLoadTest"),encoding="utf-8")
    subprocess.run(["java", "-XX:ActiveProcessorCount=4", "-Xmx1500M", "@"+str(probe), "--help"],check=True)
