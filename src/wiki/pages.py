import os, re, sys
from xml.dom import minidom

sys.path.insert (0, os.path.dirname (__file__))
from examples import EX

HERE = os.path.dirname (os.path.abspath (__file__))
REPO = os.path.abspath (os.path.join (HERE, "..", ".."))
OUT = os.path.join (HERE, "target", "out")
WIKI = os.path.abspath (os.path.join (REPO, "..", "xmlperm.wiki"))

# Parse the output of "xmlperm mutators": name -> {aliases, desc, targets, params [(name, flags, desc)]}
def parse_mutators ():
  ret = {}
  cur = None
  for line in open (os.path.join (OUT, "mutators.txt"), encoding = "utf-8").read ().splitlines ():
    if not line.strip ():
      continue
    if not line.startswith (" "):
      m = re.match (r"(\S+)(?: \(aliases: (.*)\))?$", line)
      cur = {"aliases": m.group (2).split (", ") if m.group (2) else [], "desc": None, "targets": None, "params": []}
      ret[m.group (1)] = cur
    elif cur["desc"] is None:
      cur["desc"] = line.strip ()
    elif line.strip ().startswith ("Targets: "):
      cur["targets"] = line.strip ()[len ("Targets: "):]
    else:
      m = re.match (r"\s+(\S+)(?: \(([^)]*)\))?: (.*)$", line)
      cur["params"].append ((m.group (1), m.group (2) or "", m.group (3)))
  return ret

MUT = parse_mutators ()

def pretty_xsd (s):
  x = minidom.parseString (s).toprettyxml (indent = "  ")
  return "\n".join (l for l in x.splitlines ()[1:] if l.strip ())

def example (key, intro):
  xml, xsd, mode, args = EX[key]
  out = []
  if intro:
    out.append (intro)
    out.append ("")
  out.append ("```xml")
  out.append (xml)
  out.append ("```")
  out.append ("")
  if xsd:
    out.append ("<details><summary>XML Schema used for the verdicts</summary>")
    out.append ("")
    out.append ("```xml")
    out.append (pretty_xsd (xsd))
    out.append ("```")
    out.append ("")
    out.append ("</details>")
    out.append ("")
  out.append ("Created documents:")
  out.append ("")
  out.append (open (os.path.join (OUT, key + ".md"), encoding = "utf-8").read ().rstrip ())
  out.append ("")
  return "\n".join (out)

def section (name, text, notes, examples):
  m = MUT[name]
  out = ["## " + name, ""]
  out.append (text)
  out.append ("")
  facts = "* **Targets:** " + m["targets"]
  out.append (facts)
  if m["aliases"]:
    out.append ("* **Aliases:** " + ", ".join ("`" + a + "`" for a in m["aliases"]))
  if name == "pattern":
    out.append ("* **Module:** `ph-xmlperm-xsd` (available whenever it is on the class path, always in the command line client)")
  out.append ("")
  if m["params"]:
    out.append ("| Parameter | Description |")
    out.append ("|-----------|-------------|")
    for p, flags, desc in m["params"]:
      d = desc.replace ("|", "\\|")
      if flags:
        d = "*(" + flags + ")* " + d
      out.append ("| `" + p + "` | " + d + " |")
    out.append ("")
  else:
    out.append ("No parameters besides the [common keys](Declaration-Notation#common-keys).")
    out.append ("")
  if notes:
    out.append (notes.strip ())
    out.append ("")
  for i, (key, intro) in enumerate (examples):
    out.append ("### Example" + ("" if len (examples) == 1 else " " + str (i + 1)))
    out.append ("")
    out.append (example (key, intro))
  return "\n".join (out)

LEGEND = """In the example tables, **Decl.** is the number of the declaration in the example, **Variant** the name the
mutator gives the variant (also used in the report), and **Result** the changed line(s) of the created document
(`⏎` separates lines, invisible characters are shown as `[U+XXXX]`). **Expectation** is the XML Schema expectation the
mutator derives on its own (see [[Expectations and Validation]]) - "-" means none. **XSD verdict** is the result of
validating the created document against the example schema with phoxtrot. All examples were created with the command
line client, so the values are exactly what XMLPerm produces."""

def page (filename, title, intro, sections):
  out = ["# " + title, "", intro.strip (), "", LEGEND, ""]
  out.append ("| Mutator | Description |")
  out.append ("|---------|-------------|")
  for name, _, _, _ in sections:
    out.append ("| [`" + name + "`](#" + name + ") | " + MUT[name]["desc"] + " |")
  out.append ("")
  for s in sections:
    out.append (section (*s))
  with open (os.path.join (WIKI, filename), "w", encoding = "utf-8") as f:
    f.write ("\n".join (out).rstrip () + "\n")

from prose import PAGES

if __name__ == "__main__":
  seen = set ()
  for filename, title, intro, sections in PAGES:
    page (filename, title, intro, sections)
    seen.update (s[0] for s in sections)
  missing = set (MUT) - seen
  if missing:
    print ("MISSING", missing)

OVERVIEW_INTRO = """# Mutators

A mutator creates the variants of a target. XMLPerm has 41 built-in mutators; custom ones can be added (see
[[Java API]]). The command line client lists them with `mutators` (see [[Command Line Client]]).

"Character content" is the text content of an element without child elements, the value of an attribute, or the
data of a text node, CDATA section or comment. Mutators for character content accept all these targets.

Each mutator page describes the parameters (as reported by the code) and shows at least one example with the
documents XMLPerm creates for it - for the value mutators with the values that match and the values that violate the
example schema.
"""

OVERVIEW_GOALS = """
## Which mutator for which test

| You want to test ... | Mutators |
|----------------------|----------|
| Data types and facets of an XML Schema | [`number`](Mutators-Values#number), [`datetime`](Mutators-Values#datetime), [`boolean`](Mutators-Values#boolean), [`length`](Mutators-Values#length), [`pattern`](Mutators-Values#pattern), [`enumeration`](Mutators-Values#enumeration), [`id-ref`](Mutators-Values#id-ref), [`fixed-default`](Mutators-Values#fixed-default), [`whitespace`](Mutators-Text#whitespace) |
| Cardinalities and the content model | [`occurrence`](Mutators-Structure#occurrence), [`remove`](Mutators-Structure#remove), [`duplicate`](Mutators-Structure#duplicate), [`move`](Mutators-Structure#move), [`reorder`](Mutators-Structure#reorder), [`insert`](Mutators-Structure#insert), [`rename`](Mutators-Structure#rename), [`wrap`](Mutators-Structure#wrap), [`unwrap`](Mutators-Structure#unwrap) |
| Instance attributes of XML Schema | [`nil`](Mutators-Namespaces-and-Attributes#nil), [`xsi-type`](Mutators-Namespaces-and-Attributes#xsi-type) |
| Business rules (Schematron) with specific values | [`values`](Mutators-Values#values), [`enumeration`](Mutators-Values#enumeration), [`empty`](Mutators-Structure#empty), [`remove`](Mutators-Structure#remove), [`alternative`](Mutators-Structure#alternative), [`replace`](Mutators-Structure#replace) |
| Robustness of XML processing - the same content written differently | [`char-ref`](Mutators-Text#char-ref), [`to-cdata`](Mutators-Text#to-cdata), [`to-text`](Mutators-Text#to-text), [`split-text`](Mutators-Text#split-text), [`split-cdata`](Mutators-Text#split-cdata), [`namespace`](Mutators-Namespaces-and-Attributes#namespace), [`attribute-order`](Mutators-Namespaces-and-Attributes#attribute-order), [`xml-declaration`](Mutators-Document#xml-declaration), [`encoding`](Mutators-Document#encoding) |
| Text handling of the consuming software | [`chars`](Mutators-Text#chars), [`case`](Mutators-Text#case), [`unicode-normalization`](Mutators-Text#unicode-normalization), [`whitespace`](Mutators-Text#whitespace), [`length`](Mutators-Values#length), [`regex`](Mutators-Values#regex) |
| Security and limits of parsers | [`doctype`](Mutators-Document#doctype), [`nesting`](Mutators-Structure#nesting), [`xml-attributes`](Mutators-Namespaces-and-Attributes#xml-attributes) |

"Same content written differently" means: every XML processor sees the same information, so the XML Schema verdict
does not change - a consumer that reacts differently has a bug.

## Mutators and the XML Schema

Most mutators do not use an XML Schema at all. Those that do take from it what their parameters leave open, and
everything they take can also be stated as a parameter - except the cases in this table. The
[[Schema Coverage]] writes all other schema information as parameters, so its documents also work without the
schema.

| Mutator | Needs the schema for |
|---------|----------------------|
| [`xsi-type`](Mutators-Namespaces-and-Attributes#xsi-type) | Its main purpose: the types of the hierarchy (derived, base and abstract types) and every derived expectation. Without a schema only given `types` and an unknown type are set, none known to be invalid |
| [`pattern`](Mutators-Values#pattern) | Patterns of more than one restriction step |
| [`enumeration`](Mutators-Values#enumeration) | Code lists of types that are not string based (numbers, dates, ...): without a schema, stated codes are treated as strings, so their invalid values are claimed to be invalid |
| [`nil`](Mutators-Namespaces-and-Attributes#nil) | The fixed value of a nillable element, which makes the nilled empty element invalid |

Fully stated by parameters: [`occurrence`](Mutators-Structure#occurrence) (`min`, `max`),
[`fixed-default`](Mutators-Values#fixed-default) (`fixed`, `default`), [`number`](Mutators-Values#number) and
[`datetime`](Mutators-Values#datetime) (`type`, bounds, digits, `explicit-timezone`),
[`length`](Mutators-Values#length) (`min-length`, `max-length`), [`id-ref`](Mutators-Values#id-ref) (`kind`); the
[`boolean`](Mutators-Values#boolean) mutator needs nothing from the schema.
"""

def overview ():
  out = [OVERVIEW_INTRO]
  out.append ("## All mutators")
  out.append ("")
  out.append ("| Mutator | Aliases | Targets | Description |")
  out.append ("|---------|---------|---------|-------------|")
  rows = []
  for filename, title, intro, sections in PAGES:
    for s in sections:
      rows.append ((s[0], filename[:-3]))
  for name, pagename in sorted (rows):
    m = MUT[name]
    out.append ("| [`" + name + "`](" + pagename + "#" + name + ") | " + ", ".join ("`" + a + "`" for a in m["aliases"]) +
                " | " + m["targets"] + " | " + m["desc"].replace ("|", "\\|") + " |")
  out.append (OVERVIEW_GOALS)
  with open (os.path.join (WIKI, "Mutators.md"), "w", encoding = "utf-8") as f:
    f.write ("\n".join (out).rstrip () + "\n")

overview ()
