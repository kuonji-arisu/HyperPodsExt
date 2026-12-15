"""Build a reproducible source archive without depending on the enclosing Git repository."""
from hashlib import sha256
from pathlib import Path
import re
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED


ROOT = Path(__file__).resolve().parents[1]
FILES = """
.gitattributes .gitignore AGENTS.md LICENSE README.md docs/logo.svg
gradlew gradlew.bat gradle.properties settings.gradle.kts build.gradle.kts
gradle/libs.versions.toml gradle/wrapper/gradle-wrapper.jar gradle/wrapper/gradle-wrapper.properties
app/build.gradle.kts app/proguard-rules.pro app/src/main/AndroidManifest.xml
app/src/main/resources/META-INF/xposed/java_init.list
app/src/main/resources/META-INF/xposed/module.prop
app/src/main/resources/META-INF/xposed/scope.list
checks/package_source.py checks/verify_apk.py
""".split()
PATTERNS = ("app/src/main/kotlin/**/*.kt", "app/src/main/res/**/*.xml",
            "checks/*Fixture.kt", "checks/stubs/*.kt")


def package():
    version = re.search(r'versionName\s*=\s*"([\w.-]+)"', (ROOT / "app/build.gradle.kts").read_text("utf-8"))
    if not version:
        raise ValueError("Missing versionName")
    paths = {ROOT / name for name in FILES}
    for pattern in PATTERNS:
        matches = list(ROOT.glob(pattern))
        if not matches:
            raise ValueError(f"No files for {pattern}")
        paths.update(matches)

    target = ROOT / "dist" / f"HyperPodsExt-{version[1]}-source.zip"
    target.parent.mkdir(exist_ok=True)
    with TemporaryDirectory(dir=target.parent) as folder:
        temp = Path(folder) / target.name
        with ZipFile(temp, "w") as archive:
            for path in sorted(paths, key=lambda p: p.relative_to(ROOT).as_posix()):
                name = path.relative_to(ROOT).as_posix()
                if path.resolve() != path or not path.is_file():
                    raise ValueError(f"Missing file or unexpected link: {name}")
                data = path.read_bytes()
                if path.suffix != ".jar":
                    data = data.replace(b"\r\n", b"\n")
                    if name == "gradlew.bat":
                        data = data.replace(b"\n", b"\r\n")
                entry = ZipInfo(name)
                entry.create_system = 3
                entry.external_attr = (0o100755 if name == "gradlew" else 0o100644) << 16
                archive.writestr(entry, data, compress_type=ZIP_DEFLATED, compresslevel=9)
        with ZipFile(temp) as archive:
            if archive.testzip() or len(archive.namelist()) != len(paths):
                raise ValueError("Archive verification failed")
        temp.replace(target)
    print(target.name, len(paths), "files", target.stat().st_size, "bytes")
    print("SHA256", sha256(target.read_bytes()).hexdigest())


if __name__ == "__main__":
    package()
