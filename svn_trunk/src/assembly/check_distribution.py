#!/usr/bin/env python3
import io
import os
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path


def require(condition, message):
    if not condition:
        raise RuntimeError(message)


def main(path):
    with zipfile.ZipFile(path) as distribution:
        names = set(distribution.namelist())
        root = "JDownloader/"
        for name in (
            "run.sh",
            "run.bat",
            "JDownloader-sources.jar",
            "libs/sevenzipjbinding.jar",
            "libs/sevenzipjbindingWin.jar",
            "libs/sevenzipjbindingLinux.jar",
            "libs/dbus/libunix-java.so",
            "tools/linux/ffmpeg/i386/ffmpeg",
            "tools/Windows/ffmpeg/i386/ffmpeg.exe",
            "languages/en_GB.loc",
            "jd/plugins/hoster/DirectHTTP.class",
            "jd/plugins/decrypter/Ftp.class",
        ):
            require(root + name in names, "Missing distribution file: " + name)
        require(sum(n.startswith(root + "jd/plugins/hoster/") and n.endswith(".class") for n in names) >= 500, "Missing host plugins")
        require(sum(n.startswith(root + "jd/plugins/decrypter/") and n.endswith(".class") for n in names) >= 250, "Missing crawler plugins")
        require(any(n.startswith(root + "themes/standard/") for n in names), "Missing themes")
        require(any(n.startswith(root + "translations/") for n in names), "Missing translations")
        require(not any(n.startswith(root + prefix) for n in names for prefix in ("cfg/", "logs/", "tmp/")), "Distribution contains runtime data")
        require(distribution.getinfo(root + "run.sh").external_attr >> 16 & 0o111, "run.sh is not executable")
        require(distribution.getinfo(root + "tools/linux/ffmpeg/i386/ffmpeg").external_attr >> 16 & 0o111, "Linux ffmpeg is not executable")
        jar_data = distribution.read(root + "JDownloader-sources.jar")

    with zipfile.ZipFile(io.BytesIO(jar_data)) as jar:
        entries = set(jar.namelist())
        for name in (
            "org/jdownloader/launcher/JDLauncher.class",
            "org/jdownloader/captcha/v2/solver/lmstudio/LMStudioSolver.class",
            "jd/nutils/SimpleFTP.class",
            "org/bouncycastle/jce/provider/BouncyCastleProvider.class",
            "org/brotli/dec/BrotliInputStream.class",
            "com/github/weisj/jsvg/SVGDocument.class",
        ):
            require(name in entries, "Missing JAR entry: " + name)

    with tempfile.TemporaryDirectory() as temporary:
        jar_path = Path(temporary) / "JDownloader-sources.jar"
        jar_path.write_bytes(jar_data)
        probe = Path(__file__).with_name("DistributionProbe.java")
        subprocess.run(["javac", "-cp", str(jar_path), "-d", temporary, str(probe)], check=True)
        subprocess.run(["java", "-cp", temporary + os.pathsep + str(jar_path), "DistributionProbe"], check=True)
    print("Distribution checks passed")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: check_distribution.py <distribution.zip>")
    main(sys.argv[1])
