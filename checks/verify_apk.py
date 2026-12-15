"""Offline check of APK contents and signer. Requires Android build-tools on PATH."""
import argparse
import hashlib
from pathlib import Path
import shutil
import struct
import subprocess
import zipfile


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def definitions(data):
    # Standard DEX: follow class_defs -> type_ids -> string_ids. References are not definitions.
    require(data[:4] == b"dex\n", "Unexpected DEX format")
    def uint(offset):
        return struct.unpack_from("<I", data, offset)[0]
    for i in range(uint(96)):
        index = uint(uint(100) + 32 * i)
        descriptor = uint(uint(68) + 4 * index)
        pos = uint(uint(60) + 4 * descriptor)
        while data[pos] & 128:
            pos += 1
        yield data[pos + 1:data.index(b"\0", pos + 1)]


def verify(path, unsigned=False):
    aapt = shutil.which("aapt2")
    require(aapt, "Add Android build-tools to PATH")
    info = subprocess.check_output([aapt, "dump", "badging", str(path)]).decode("utf-8")
    require("package: name='com.kuontech.hyperpodsext'" in info, "Unexpected application ID")
    require("application-label:'HyperPodsExt'" in info, "Unexpected application name")
    require("application: label='HyperPodsExt' icon='res/" in info, "Missing application icon")
    require("uses-permission:" not in info, "Unexpected Android permission")
    if not unsigned:
        signer = shutil.which("apksigner")
        require(signer, "Add Android build-tools to PATH")
        subprocess.run([signer, "verify", "--verbose", str(path)], check=True)
    else:
        print("Unsigned build inspection only. Signature NOT checked.")
    with zipfile.ZipFile(path) as apk:
        def meta(key):
            return apk.read("META-INF/xposed/" + key).decode().strip()
        require(meta("scope.list") == "com.xiaomi.bluetooth", "Unexpected scope")
        require(meta("java_init.list") == "com.kuontech.hyperpodsext.Entry", "Unexpected entry")
        require(set(meta("module.prop").splitlines()) == {
            "minApiVersion=102", "targetApiVersion=102", "staticScope=true", "autoHotReload=false"
        }, "Unexpected module metadata")
        classes = set()
        for name in apk.namelist():
            if name.endswith(".dex"):
                classes.update(definitions(apk.read(name)))
        # Only Entry has a stable binary name after R8 optimization.
        names = ["Entry"]
        if "application-debuggable" in info:
            names.extend(["HookSession", "AirPods5", "FastConnect"])
        for name in names:
            require(f"Lcom/kuontech/hyperpodsext/{name};".encode() in classes, "Missing " + name)
        for prefix in (b"Lio/github/libxposed/api/", b"Lcom/android/bluetooth/",
                       b"Lcom/kuontech/hyperpodsext/SessionFixture", b"Lcom/kuontech/hyperpodsext/EntryFixture",
                       b"Lcom/kuontech/hyperpodsext/Dispatch", b"Landroid/", b"Lcom/xiaomi/bluetooth/"):
            require(not any(c.startswith(prefix) for c in classes), f"Bundled dependency: {prefix}")
    print("PASS: identity, icon, permissions, scope, entry, metadata and DEX definitions")
    print("Bytes", path.stat().st_size)
    print("SHA256", hashlib.sha256(path.read_bytes()).hexdigest())


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path)
    parser.add_argument("--unsigned", action="store_true", help="Inspect an unsigned build before signing")
    args = parser.parse_args()
    verify(args.apk, args.unsigned)

