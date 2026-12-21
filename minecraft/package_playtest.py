"""Build a local two-owner bundle from an explicitly verified release JAR."""
from hashlib import sha256
from pathlib import Path
import tempfile
from zipfile import ZipFile, ZIP_DEFLATED

from verify_package import main as verify

ROOT = Path(__file__).resolve().parent


def package():
    jar = ROOT / "build/libs/vecino-0.1.0.jar"
    verify(jar)
    guide = (ROOT / "README.md").read_text("utf-8").split("## Local development")[0]
    guide = guide.replace("../worker/README.md", "worker/README.md")
    guide = guide.replace("src/main/resources/data/vecino/recipe", "recipes")
    guide += "\n## Owner playtest\n" + (ROOT / "README.md").read_text("utf-8").split("## Owner playtest")[1]
    files = {jar.name: jar.read_bytes(), "README.md": guide.encode("utf-8")}
    with ZipFile(jar) as z:
        files["worker/README.md"] = z.read("runtime/worker/README.md")
        for name in z.namelist():
            if name.startswith("data/vecino/recipe/") and name.endswith(".json"):
                files["recipes/" + Path(name).name] = z.read(name)
    if len(files) != 12:
        raise ValueError("Expected all nine recipes")
    files["SHA256SUMS.txt"] = "".join(
        f"{sha256(content).hexdigest()}  {name}\n" for name, content in sorted(files.items())
    ).encode("utf-8")
    output = ROOT / "build/distributions/vecino-private-playtest.zip"
    output.parent.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output.parent) as folder:
        temp = Path(folder) / output.name
        with ZipFile(temp, "w", ZIP_DEFLATED) as z:
            for name, data in files.items():
                z.writestr(name, data)
        with ZipFile(temp) as z:
            if z.testzip() or set(z.namelist()) != set(files):
                raise ValueError("Bundle verification failed")
        temp.replace(output)
    print(output)
    print(sha256(files[jar.name]).hexdigest(), jar.name)


if __name__ == "__main__":
    package()
