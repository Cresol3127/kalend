"""Hash metadata only. Do not open the real database or user preferences."""
from pathlib import Path
import hashlib
import os

home = Path.home()
roots = [home / ".java/.userPrefs/de/cresol/calendula",
         Path(os.getenv("XDG_DATA_HOME", home / ".local/share")) / "calendula-desktop",
         home / ".local/share/radicale", Path("/var/lib/radicale"),
         home / "pi-migration/radicale"]
if os.getenv("PARITY_RADICALE_STORAGE"):
    roots.append(Path(os.environ["PARITY_RADICALE_STORAGE"]))
for root in roots:
    if not root.exists():
        print(root, "absent")
        continue
    digest = hashlib.sha256()
    for path in sorted([root, *root.rglob("*")]):
        attr = path.lstat()
        digest.update(f"{path}:{attr.st_mtime_ns}:{attr.st_size}\n".encode())
    print(root, digest.hexdigest())
