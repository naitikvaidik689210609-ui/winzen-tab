#!/usr/bin/env python3
"""Build the jar without Maven. Usage: python3 package_jar.py <folder with Paper jars>
Point it at your server's "libraries" folder (start Paper 26.3 once so it exists). Needs JDK 25."""
import pathlib, shutil, subprocess, sys, zipfile, os

if len(sys.argv) != 2:
    sys.exit(__doc__)
root = pathlib.Path(__file__).resolve().parent
jars = [str(p.resolve()) for p in pathlib.Path(sys.argv[1]).rglob("*.jar")]
if not jars:
    sys.exit("No jars found in " + sys.argv[1])
classes = root / "target" / "classes"
shutil.rmtree(classes, ignore_errors=True)
classes.mkdir(parents=True)
sources = [str(p) for p in (root / "src/main/java").rglob("*.java")]
subprocess.run(["javac", "--release", "25", "-encoding", "UTF-8", "-cp", os.pathsep.join(jars),
                "-d", str(classes), *sources], check=True)
out = root / "target" / "WinZenTab-1.0.0.jar"
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as jar:
    jar.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\n\r\n")
    for base in (classes, root / "src/main/resources"):
        for file in sorted(base.rglob("*")):
            if file.is_file():
                jar.write(file, file.relative_to(base).as_posix())
print("Wrote", out)
