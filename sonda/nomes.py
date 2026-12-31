import glob, plistlib, subprocess, re, sys
roots = ["/System/Library/PrivateFrameworks", "/System/Library/Frameworks", "/System/Library/ExtensionKit/Extensions", "/System/Applications/Shortcuts.app"]
roots += glob.glob("/Library/Developer/CoreSimulator/Volumes/*/Library/Developer/CoreSimulator/Profiles/Runtimes/*/Contents/Resources/RuntimeRoot/System/Library/PrivateFrameworks")
files = []
for r in roots:
    out = subprocess.run(["find", r, "(", "-ipath", "*workflow*", "-o", "-ipath", "*shortcut*", "-o", "-ipath", "*focus*", "-o", "-ipath", "*donotdisturb*", ")", "(", "-name", "*.loctable", "-o", "-ipath", "*pt_BR.lproj/*.strings", "-o", "-ipath", "*pt_BR.lproj/*.stringsdict", ")"], capture_output=True, text=True).stdout.split("\n")
    files += [f for f in out if f]
print("NOMES>", len(files), "arquivos")
want = re.compile(r"focus|turned off|\buntil\b|event ends|I leave|^turn$|^toggle$|^on$|^off$|^time$|choose variable|select variable|^rename$|duplicate|x-callback|could not be found|couldn.t be found|current time|arrive", re.I)
seen = set()
for f in files:
    try: d = plistlib.load(open(f, "rb"))
    except Exception as e: continue
    if f.endswith(".loctable"): pt, en = d.get("pt_BR") or d.get("pt") or {}, d.get("en", {})
    else: pt, en = d, {}
    for k, v in pt.items():
        e = en.get(k, k)
        if want.search(str(k)) or want.search(str(e)):
            line = f"{str(e)[:90]!r} => {str(v)[:140]!r}"
            if line not in seen and len(str(k)) < 160:
                seen.add(line); print("NOMES>", f.split("/")[-2][:30], line)
