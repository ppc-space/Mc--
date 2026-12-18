"""Boot/reboot a disposable Forge server with the actual release JAR, never a dev build."""
import argparse
import hashlib
import os
from pathlib import Path
from queue import Empty, Queue
import re
import shutil
import subprocess
import threading
import time
from zipfile import ZipFile


CORE = "void_aperture:orbit_printer_core"
POS = "0 250 0"


def run(server, java_home, fresh):
    label = "boot" if fresh else "reboot"
    with (server / f"orbit-qa-{label}.log").open("w", encoding="utf-8") as log:
        env = dict(os.environ, JAVA_HOME=str(java_home),
                   PATH=str(java_home / "bin") + os.pathsep + os.environ.get("PATH", ""))
        p = subprocess.Popen(["bash", "./run.sh", "nogui"], cwd=server, env=env,
                             stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                             stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
        queue = Queue()

        def read():
            for line in p.stdout:
                queue.put(line)
            queue.put(None)

        threading.Thread(target=read, daemon=True).start()

        def expect(pattern, timeout=40):
            deadline = time.monotonic() + timeout
            while time.monotonic() < deadline:
                try:
                    line = queue.get(timeout=max(0, deadline - time.monotonic()))
                except Empty:
                    break
                if line is None:
                    raise RuntimeError(f"{label}: server exited waiting for {pattern}; see {log.name}")
                log.write(line)
                log.flush()
                match = re.search(pattern, line)
                if match:
                    return match
            raise RuntimeError(f"{label}: timeout waiting for {pattern}; see {log.name}")

        def command(text):
            p.stdin.write(text + "\n")
            p.stdin.flush()

        try:
            expect(r'Done \([0-9.]+s\)!', timeout=420)
            if fresh:
                command("execute in minecraft:overworld run forceload add 0 0")
                expect(r"Marked chunk|already marked")
                command(f"execute in minecraft:overworld run setblock {POS} {CORE}")
                expect(r"Changed the block")
            prefix = f"execute in minecraft:overworld run data get block {POS}"
            command(prefix + " Phase")
            expect(r'has the following block data: "IDLE"')
            command(prefix + " Station")
            station = expect(r"has the following block data: (\[I;[^\]]+\])").group(1)
            command("save-all flush")
            expect(r"Saved the game")
            command("stop")
            if p.wait(timeout=60):
                raise RuntimeError(f"{label}: abnormal exit; see {log.name}")
            return station
        finally:
            if p.poll() is None:
                try:
                    command("stop")
                    p.wait(timeout=15)
                except (BrokenPipeError, subprocess.TimeoutExpired):
                    p.terminate()
                    try:
                        p.wait(timeout=10)
                    except subprocess.TimeoutExpired:
                        p.kill()
                        p.wait()


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("jar", type=Path)
    cli.add_argument("server", type=Path, help="fresh isolated Forge 47.4.28 server")
    cli.add_argument("java_home", type=Path)
    args = cli.parse_args()
    jar, server, java_home = (p.resolve() for p in (args.jar, args.server, args.java_home))
    if not (server / ".orbit-qa-disposable").is_file() or (server / "orbit-qa-world").exists():
        cli.error("server must be marked .orbit-qa-disposable and not contain orbit-qa-world")
    if not (server / "run.sh").is_file() or not (server / "libraries/net/minecraftforge/forge/1.20.1-47.4.28/unix_args.txt").is_file():
        cli.error("install the Forge 47.4.28 dedicated server before running QA")
    if not (server / "eula.txt").is_file() or "eula=true" not in (server / "eula.txt").read_text().splitlines():
        cli.error("server operator must first personally accept the Minecraft EULA")
    if (server / "server.properties").exists():
        cli.error("start with a disposable installation without server.properties")
    with ZipFile(jar) as package:
        if package.testzip() or "dev/voidaperture/orbitprint/Printer.class" not in package.namelist():
            cli.error("invalid JAR or missing actual Orbit printer")
    mods = server / "mods"
    mods.mkdir(exist_ok=True)
    if any(mods.iterdir()):
        cli.error("the disposable server's mods directory must be empty")
    shutil.copyfile(jar, mods / jar.name)
    (server / "server.properties").write_text(
        "server-ip=127.0.0.1\nserver-port=0\nlevel-name=orbit-qa-world\n"
        "level-type=minecraft\\:flat\nview-distance=3\nsimulation-distance=3\n",
        encoding="ascii")
    first = run(server, java_home, True)
    second = run(server, java_home, False)
    if first != second:
        raise RuntimeError(f"printer station UUID changed across reload: {first} / {second}")
    print("Forge boot, Orbit registry, BlockEntity phase/UUID, save + clean reboot: PASS")
    print("SHA-256", hashlib.file_digest(jar.open("rb"), "sha256").hexdigest())


if __name__ == "__main__":
    main()
