import difflib, glob, json, os, re, shutil, subprocess, sys, unicodedata

sys.path.insert (0, os.path.dirname (__file__))
from examples import EX

REPO = os.path.abspath (os.path.join (os.path.dirname (__file__), "..", ".."))
JAR = sorted (glob.glob (os.path.join (REPO, "ph-xmlperm-cli", "target", "ph-xmlperm-cli-*-shaded.jar")))[-1]
GC = os.path.join (REPO, "ph-xmlperm-genericode", "src", "test", "resources", "external", "currency.gc")
BASE = os.path.join (REPO, "src", "wiki", "target", "work")
OUT = os.path.join (REPO, "src", "wiki", "target", "out")

def visible (s):
  r = []
  for c in s:
    cat = unicodedata.category (c)
    if c == "\t":
      r.append ("\\t")
    elif c == "\r":
      r.append ("\\r")
    elif cat in ("Cc", "Cf", "Zl", "Zp", "Mn", "Co") or (cat == "Zs" and c != " "):
      r.append ("[U+%04X]" % ord (c))
    else:
      r.append (c)
  return "".join (r)

def cell (s):
  s = visible (s).replace ("|", "\\|")
  # a backtick inside is not expected
  if s.startswith (" ") or s.endswith (" "):
    s = s.replace (" ", "␣")
  return "`" + s + "`"

def expectation (d):
  e = d.get ("schemaExpectation")
  if not e or e == "unspecified":
    return "-"
  return e + " (" + d.get ("schemaExpectationSource", "?") + ")"

def decode (b):
  if b.startswith (b"\xef\xbb\xbf"):
    return b[3:].decode ("utf-8"), "UTF-8 BOM"
  if b.startswith (b"\xfe\xff") or b.startswith (b"\xff\xfe"):
    return b.decode ("utf-16"), "UTF-16 BOM " + b[:2].hex (" ").upper ()
  if len (b) > 1 and b[1] == 0:
    return b.decode ("utf-16-le"), "no BOM, UTF-16LE"
  m = re.match (rb'<\?xml[^>]*encoding="([^"]+)"', b)
  enc = m.group (1).decode () if m else "utf-8"
  try:
    return b.decode (enc), None
  except Exception:
    return b.decode ("latin-1"), None

def run (name, xml, xsd, mode, args):
  d = os.path.join (BASE, name)
  shutil.rmtree (d, ignore_errors = True)
  os.makedirs (d)
  with open (os.path.join (d, "input.xml"), "w", encoding = "utf-8") as f:
    f.write ('<?xml version="1.0" encoding="UTF-8"?>\n' + xml + "\n")
  stripped = re.sub (r'[ \t\r\n]*<\?xmlperm.*?\?>', '', xml, flags = re.S).lstrip ()
  with open (os.path.join (d, "base.xml"), "w", encoding = "utf-8") as f:
    f.write ('<?xml version="1.0" encoding="UTF-8"?>\n<?xmlperm mutator="identity"?>\n' + stripped + "\n")
  if "genericode" in xml:
    shutil.copy (GC, d)
  cmd = ["java", "-jar", JAR, "generate", "-q", "-o", os.path.join (d, "out")]
  if xsd:
    with open (os.path.join (d, "schema.xsd"), "w", encoding = "utf-8") as f:
      f.write (xsd)
    cmd += ["--xsd", os.path.join (d, "schema.xsd")]
  cmd += args + [os.path.join (d, "input.xml"), os.path.join (d, "base.xml")]
  p = subprocess.run (cmd, capture_output = True, text = True)
  rep = json.load (open (os.path.join (d, "out", "xmlperm-report.json"), encoding = "utf-8"))
  inp = [i for i in rep["inputs"] if i["baseName"] == "input"][0]
  if inp.get ("messages"):
    print (name, "MESSAGES", inp["messages"], file = sys.stderr)
  if p.returncode not in (0, 1):
    print (name, "EXIT", p.returncode, p.stderr, file = sys.stderr)
  basebytes = open (os.path.join (d, "out", "base-1-1.xml"), "rb").read ()
  baselines = basebytes.decode ("utf-8").splitlines ()
  docs = []
  for doc in inp.get ("documents", []):
    b = open (os.path.join (d, "out", doc["file"]), "rb").read ()
    m = doc["mutations"][0]
    docs.append ({"file": doc["file"], "name": m["name"], "decl": m["declaration"], "known": m.get ("knownInvalid", False),
                  "expect": expectation (doc), "verdict": doc.get ("xsd", {}).get ("verdict"),
                  "met": doc.get ("xsd", {}).get ("expectationMet"), "bytes": b})
  return {"name": name, "xml": xml, "xsd": xsd, "mode": mode, "docs": docs, "baselines": baselines,
          "declarations": inp.get ("declarations", []), "exit": p.returncode}

def render (r):
  lines = []
  has_xsd = r["xsd"] is not None
  if r["mode"] == "table":
    hdr = "| Decl. | Variant | Result | Expectation |" + (" XSD verdict |" if has_xsd else "")
    lines.append (hdr)
    lines.append ("|---|---|---|---|" + ("---|" if has_xsd else ""))
    for x in r["docs"]:
      text, _ = decode (x["bytes"])
      new = text.splitlines ()
      plus = [l[2:] for l in difflib.ndiff (r["baselines"], new) if l.startswith ("+ ")]
      minus = [l[2:] for l in difflib.ndiff (r["baselines"], new) if l.startswith ("- ")]
      if plus:
        res = " ⏎ ".join (cell (l.strip ()) if i == 0 else cell (l) for i, l in enumerate (plus))
      elif minus:
        res = "removed: " + " ⏎ ".join (cell (l.strip ()) for l in minus)
      else:
        res = "unchanged"
      row = "| " + str (x["decl"]) + " | " + x["name"].replace ("|", "\\|") + " | " + res + " | " + x["expect"] + " |"
      if has_xsd:
        row += " " + (x["verdict"] or "-") + " |"
      lines.append (row)
  elif r["mode"] == "doc":
    for x in r["docs"]:
      text, _ = decode (x["bytes"])
      body = "\n".join (text.splitlines ()[1:])
      parts = []
      if x["expect"] != "-":
        parts.append ("expectation " + x["expect"])
      if has_xsd:
        parts.append ("XSD verdict " + (x["verdict"] or "-"))
      lines.append ("**" + x["name"] + "**" + (" - " + ", ".join (parts) if parts else "") + ":")
      lines.append ("")
      lines.append ("```xml")
      lines.append (body)
      lines.append ("```")
      lines.append ("")
  else:
    for x in r["docs"]:
      text, bom = decode (x["bytes"])
      tl = text.splitlines ()
      idx = next ((i for i, l in enumerate (tl) if l.startswith ("<Order")), len (tl))
      shown = tl if r["mode"] == "full" else tl[:idx + 1]
      head = "**" + x["name"] + "**"
      if bom:
        head += " (" + bom + ")"
      lines.append (head + ":")
      lines.append ("")
      lines.append ("```xml")
      lines.append ("\n".join (visible (l) for l in shown))
      lines.append ("```")
      lines.append ("")
  return "\n".join (lines)

def write_mutator_list ():
  p = subprocess.run (["java", "-jar", JAR, "mutators"], capture_output = True, text = True, check = True)
  with open (os.path.join (OUT, "mutators.txt"), "w", encoding = "utf-8") as f:
    f.write (p.stdout)

if __name__ == "__main__":
  os.makedirs (OUT, exist_ok = True)
  write_mutator_list ()
  names = sys.argv[1:] or list (EX)
  summary = []
  for n in names:
    xml, xsd, mode, args = EX[n]
    r = run (n, xml, xsd, mode, args)
    md = render (r)
    with open (os.path.join (OUT, n + ".md"), "w", encoding = "utf-8") as f:
      f.write (md + "\n")
    notmet = [x["name"] for x in r["docs"] if x["met"] is False]
    summary.append (n + ": " + str (len (r["docs"])) + " docs" + (" NOT MET " + str (notmet) if notmet else ""))
  print ("\n".join (summary))
