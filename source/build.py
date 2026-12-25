"""Build the recovered SRG source directly against the Forge 1.20.1 client ABI."""
import hashlib
import json
import os
from pathlib import Path
import subprocess as sp
from concurrent.futures import ThreadPoolExecutor
from zipfile import ZipFile
from tempfile import TemporaryDirectory

ROOT = Path(__file__).resolve().parent
CACHE = ROOT / ".forge"
VERSION = "1.20.1-47.3.0"
ARTIFACT = ROOT / "PocketPages-3.1.2.jar"
CACHE.mkdir(exist_ok=True)
os.chdir(CACHE)


def fetch(path, urls, checksum):
    file = Path(path)
    file.parent.mkdir(parents=True, exist_ok=True)
    algorithm = "sha1" if len(checksum) == 40 else "sha256"

    def valid():
        return file.is_file() and hashlib.new(algorithm, file.read_bytes()).hexdigest() == checksum

    if valid():
        return
    for url in dict.fromkeys(urls):
        if not url:
            continue
        sp.run(["curl", "-fsSL", "--retry", "2", "-o", str(file), url])
        if valid():
            return
    raise RuntimeError(f"Missing dependency or checksum mismatch: {file}")


def archive(name):
    return Path("jars") / name["path"]


def dependencies():
    fetch("installer.jar", [
        f"https://maven.minecraftforge.net/net/minecraftforge/forge/{VERSION}/forge-{VERSION}-installer.jar"
    ], "6018abce95cc058768e365865fd7cf3bd31b5c553231daf885dc385fcd6d875a")
    fetch("vanilla.json", [
        "https://piston-meta.mojang.com/v1/packages/501dc2115dd306a9e2a78e5033881462abdcc8bc/1.20.1.json"
    ], "501dc2115dd306a9e2a78e5033881462abdcc8bc")
    vanilla = json.loads(Path("vanilla.json").read_bytes())
    with ZipFile("installer.jar") as jar:
        profile = json.loads(jar.read("install_profile.json"))
        forge = json.loads(jar.read("version.json"))
        Path("client.lzma").write_bytes(jar.read("data/client.lzma"))
        for f in jar.namelist():
            if f.startswith("maven/") and f.endswith(".jar"):
                dest = Path("jars") / f[6:]
                dest.parent.mkdir(parents=True, exist_ok=True)
                dest.write_bytes(jar.read(f))

    cp = {}
    lookup = {}
    for data in (forge, vanilla, profile):
        for lib in data["libraries"]:
            if "artifact" not in lib["downloads"] or "natives-" in lib["name"]:
                continue
            a = lib["downloads"]["artifact"]
            cp[archive(a)] = a
            lookup[lib["name"]] = str(archive(a))

    def download(pair):
        file, a = pair
        fetch(file, [a["url"], "https://repo.maven.apache.org/maven2/" + a["path"],
                     "https://maven.minecraftforge.net/" + a["path"]], a["sha1"])

    with ThreadPoolExecutor(8) as pool:
        list(pool.map(download, cp.items()))
    for kind, path in [("client", "client.jar"), ("client_mappings", "moj.txt")]:
        a = vanilla["downloads"][kind]
        fetch(path, [a["url"]], a["sha1"])

    if not Path("ready").is_file() or not all(Path(n).exists() for n in ("patched.jar","srg.jar")):
        with ZipFile(next(Path("jars").rglob("mcp_config*.zip"))) as z:
            Path("map.txt").write_bytes(z.read("config/joined.tsrg"))
        files = dict(MAPPINGS="map.txt", MOJMAPS="moj.txt", MERGED_MAPPINGS="srg.txt",
                     MINECRAFT_JAR="client.jar", MC_SLIM="slim.jar", MC_EXTRA="extra.jar",
                     MC_SRG="srg.jar", PATCHED="patched.jar", BINPATCH="client.lzma")
        for i in (5, 6, 8, 9):
            proc = profile["processors"][i]
            args = [os.path.abspath(files[s[1:-1]]) if s.startswith("{") else s for s in proc["args"]]
            with ZipFile(lookup[proc["jar"]]) as z:
                manifest = z.read("META-INF/MANIFEST.MF").decode()
            main = manifest.split("Main-Class: ")[1].splitlines()[0]
            libs = os.pathsep.join(lookup[k] for k in [proc["jar"]] + proc["classpath"])
            sp.run(["java", "-XX:ActiveProcessorCount=4", "-cp", libs, main, *args], check=True)
        Path("ready").write_text(VERSION)
    return os.pathsep.join(["patched.jar","srg.jar", *map(str, cp)])


def compile_java(src, out, cp):
    files = sorted((ROOT / src).rglob("*.java"))
    out.mkdir(exist_ok=True)
    sp.run(["javac", "--release", "17", "-encoding", "UTF-8", "-proc:none", "-g",
            "-Xlint:unchecked", "-cp", cp, "-d", str(out), *map(str, files)], check=True)


if __name__ == "__main__":
    libs = dependencies()
    with TemporaryDirectory(dir=CACHE) as temp:
        tmp = Path(temp)
        compile_java("clean", tmp/"main", libs)
        manifest = tmp/"manifest.mf"
        manifest.write_text("Manifest-Version: 1.0\nMixinConfigs: pocketpages.mixins.json\n\n")
        sp.run(["jar","--create","--file",str(ARTIFACT),"--manifest",str(manifest),"-C",str(tmp/"main"),".",
                "-C",str(ROOT/"resources"),"."], check=True)
        cp = str(ARTIFACT) + os.pathsep + libs
        for src, main, args in [("test", "Regression", [str(ARTIFACT)]), ("fixtures","StorageCheck",[])]:
            compile_java(src, tmp/src, cp)
            cp = str(tmp/src) + os.pathsep + cp
            sp.run(["java","-Xverify:all","-cp",cp+os.pathsep+str(CACHE/"extra.jar"),"dev.pages."+main,*args], check=True)
    print("Built and tested", ARTIFACT)
