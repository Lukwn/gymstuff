"""Genera app/src/main/assets/exercises.json.

Fuentes:
  free-exercise-db.json  datos de https://github.com/yuhonas/free-exercise-db (Unlicense). Sin imágenes.
  names_es*.json         nombres en español propios: {"<id>": "<nombre>"}
  gymup_ids.json         {"<id>": <id numérico en GymUp>}, solo para importar copias de seguridad.
"""
import glob, json, os

here = os.path.dirname(os.path.abspath(__file__))
load = lambda n: json.load(open(os.path.join(here, n), encoding="utf8"))
names = {}
for f in sorted(glob.glob(os.path.join(here, "names_es*.json"))):
    names.update(json.load(open(f, encoding="utf8")))
gymup = load("gymup_ids.json")
enum = lambda s: s.upper().replace(" ", "_").replace("-", "_") if s else None

out, missing = [], []
for x in load("free-exercise-db.json"):
    if x["id"] not in names:
        missing.append(x["id"])
    out.append({
        "key": x["id"],
        "name": names.get(x["id"], x["name"]),
        "nameEn": x["name"],
        "muscle": enum(x["primaryMuscles"][0]),
        "secondary": [enum(m) for m in x["secondaryMuscles"]],
        "equipment": enum(x["equipment"]),
        "category": enum(x["category"]),
        "mechanic": enum(x["mechanic"]),
        "force": enum(x["force"]),
        "level": enum(x["level"]),
        "instructions": "\n".join(x["instructions"]),
        "gymupId": gymup.get(x["id"]),
    })
dst = os.path.join(here, "..", "app", "src", "main", "assets", "exercises.json")
json.dump(out, open(dst, "w", encoding="utf8"), ensure_ascii=False, separators=(",", ":"))
print(len(out), "ejercicios;", len(missing), "sin nombre en español")
