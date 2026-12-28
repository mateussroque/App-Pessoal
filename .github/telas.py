"""Mostra as capturas dos testes no log, reduzidas, para conferência sem baixar o artefato."""
import base64, json, pathlib, subprocess, sys

root = pathlib.Path(sys.argv[1])
for test in json.loads((root / "manifest.json").read_text()):
    for a in test.get("attachments", []):
        name = a.get("suggestedHumanReadableName", "")
        if not name[:2].isdigit():
            continue
        out = root / (name.split("_")[0] + ".jpg")
        subprocess.run(["sips", "-s", "format", "jpeg", "-s", "formatOptions", "60", "-Z", "1000",
                        str(root / a["exportedFileName"]), "--out", str(out)], check=True, capture_output=True)
        print(f"TELA {out.name} {base64.b64encode(out.read_bytes()).decode()}")
