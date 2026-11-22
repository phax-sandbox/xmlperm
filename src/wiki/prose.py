# The hand written texts of the mutator pages: (file, title, intro, [(mutator, text, notes, [(example key, intro)])])

VALUES = [
("values",
"""Replaces the character content with each of the given values - the simplest way to test a list of
known good and bad values, e.g. code values.""",
"""* The values are separated by commas; `separator` sets another separator for values that contain commas
  themselves.
* Each value is trimmed unless `trim="false"`, so `values="EUR, USD"` creates `EUR` and `USD`.
* A value equal to the current content still creates a document.
* The mutator does not know which values are valid. Declare the expectation with `schema-valid` /
  `schema-invalid`, or use separate declarations for the good and the bad values.""",
[("values", "The currency code as attribute, and values containing commas with another separator:")]),

("length",
"""Replaces the character content with random text of certain lengths. Use it to test length facets
(`length`, `minLength`, `maxLength`) and the length limits of the processing software.""",
"""* The lengths are the ones of `lengths`, plus min - 1 and min for `min-length` and max and max + 1 for
  `max-length`. Duplicate lengths create one document.
* Without any of the three keys, the length facets of the schema type of the target are used - only for atomic
  string based types (for list types the facets count items, for binary types octets).
* Lengths below `min-length` and above `max-length` are known to be invalid.
* The random text is reproducible via the seed (see [Declaration Notation](Declaration-Notation#document-declaration)).""",
[("length", "The first declaration takes the limits from the schema (`minLength` 2, `maxLength` 5), the second one uses fixed numeric lengths:")]),

("number",
"""Replaces numeric character content with values at and beyond its limits, with more digits than
allowed, with other spellings of the same value, with values that are no number, and with values derived from the
current value. The limits are named like the XML Schema facets.""",
"""The variant kinds (`mode`):

| Mode | Needs | Variants |
|------|-------|----------|
| `boundary` | a limit | Each limit and the next value beyond it (inclusive limits) or inside it (exclusive limits), one unit of the last fraction digit away (`fraction-digits`, else the scale of the limit); for `double` also `-INF`, `INF` and `NaN` |
| `precision` | `total-digits` or `fraction-digits` | Values with exactly the allowed number of fraction or total digits, and with one more |
| `lexical` | a current value of the type | The current value spelled differently: leading zeros, `+`, `-0`, trailing zeros, `.5`, `5.`, and for `double` the exponent forms |
| `invalid` | - | Values that are no number of the type: `1,5`, `1,000`, `0x1A`, non-ASCII digits, the empty string, and type specific ones such as `1E3` for `decimal` |
| `relative` | a current value of the type | The current value plus one, minus one, times ten, negated, and zero |

* Without `mode`, all applicable kinds are created; requesting `boundary` or `precision` without the keys
  they need is an error. Values equal to the current content or to an earlier variant are skipped.
* With an XML Schema, the type, the bounds and the digit facets come from the type that governs the target,
  including the bounds of built-in types such as `xs:byte` or `xs:positiveInteger`. Parameters win: `type`
  replaces the schema type, and a bound parameter replaces the schema bounds of its side. For a target whose
  schema type is not numeric a warning is reported and only the parameters are used.
* Values beyond a bound, an exclusive bound itself, too many digits and the invalid values of a stated or
  schema type are known to be invalid. Without a stated `type` and without a schema the default type
  `decimal` is only assumed, so the invalid values carry no expectation.""",
[("number", "Without parameters, everything comes from the schema type (`xs:decimal`, 0 to 1000, two fraction digits). Note that `negated` is valid for the mutator - it cannot prove the opposite - but invalid for the schema:"),
 ("number-params", "Without a schema, with the limits as parameters and only two modes:")]),

("datetime",
"""Replaces date and time character content - `xs:date`, `xs:dateTime`, `xs:time`, `xs:gYear` and
`xs:gYearMonth` - with values at and beyond its limits, other spellings, timezone variants, impossible values and
values derived from the current value.""",
"""The variant kinds (`mode`):

| Mode | Variants |
|------|----------|
| `boundary` | Each limit and the next value beyond (inclusive) or inside (exclusive) it, one day, second, year or month away, with the timezone form of the limit |
| `lexical` | The same value spelled differently: `Z` and `+00:00`, fractional seconds `.0`/`.000` or trailing zeros, midnight as `T24:00:00` of the previous day |
| `timezone` | A value with timezone without it; a value without timezone with `Z`, `+01:00`, `-05:00`, `+14:00` and `-14:00` |
| `invalid` | Impossible dates (`2023-02-29`), out of range parts, missing leading zeros, other separators and formats, timezones without colon or beyond 14:00 |
| `relative` | Plus/minus one day or second, plus one month or year, end of month, leap day, midnight |

* The type and the limits come from the parameters or the schema type; without them the type is guessed from
  the current value and the invalid values carry no expectation.
* `explicit-timezone` works like the XSD 1.1 facet `explicitTimezone`: the forbidden form is known to be
  invalid. Without the parameter it is taken from the schema.""",
[("datetime", "An `xs:date` with a lower limit from the schema:"),
 ("datetime-timezone", "Timezone presence and absence with `explicit-timezone` - required for the first value, prohibited for the second:")]),

("boolean",
"""Replaces `xs:boolean` character content with the other spelling of the same value (`true`/`1`,
`false`/`0`), the negated value in the same spelling and values that are no `xs:boolean`.""",
"""* Using this mutator states that the content is an `xs:boolean`, so the invalid values are known to be
  invalid - unless the schema type of the target is not boolean, which is reported as a warning.""",
[("boolean", None)]),

("enumeration",
"""Replaces the character content with other codes of a code list and with values derived from a code that
are not in the list.""",
"""* The codes come from `codes`, from a genericode 1.0 file (`genericode`, needs `ph-xmlperm-genericode`) or,
  without both, from the enumeration of the schema type of the target.
* `valid` creates up to `max` other codes: the first and the last one, the others chosen randomly (reproducible
  via the seed). The current value is skipped.
* `invalid` creates values derived from the current code that are not in the list: other case, one character
  changed, truncated, extended, empty and a placeholder. They are known to be invalid for string based types,
  whose enumerations compare the characters exactly.
* Stated codes (`codes`, `genericode`) are compared as strings. If the schema type of the target is not string
  based - numbers, dates and other types compare by value, e.g. `1.` equals `1.0` - the invalid values are not
  known to be invalid, and a warning is reported. Without a schema the mutator cannot know the type, so it treats
  stated codes as strings: use them without a schema only for string based types.
* The genericode file is resolved like every file referenced by a declaration: relative to the folder of the
  input or to a configured resource folder, never outside of them (see
  [Declaration Notation](Declaration-Notation#files-referenced-by-declarations)). The column is selected by its
  ID; the default is the first key column.""",
[("enumeration", "The codes come from the schema enumeration (`EUR`, `USD`, `GBP`):"),
 ("enumeration-genericode", "Valid codes only - from the genericode file `currency.gc` next to the input (codes `EUR`, `USD`, `GBP`), and from the declaration with another separator:")]),

("pattern",
"""Replaces the character content with values generated from XSD regular expressions: values that match
and values that violate the pattern facets.""",
"""* Matching values are the shortest, a typical and the longest value (repetitions at the minimum, random, and at
  the maximum or minimum + 10). Identical values are created once.
* Violating values have one repetition too few or too many, a character outside a class, or are empty.
* Several `pattern` keys are alternatives, like the patterns of one XSD restriction step; without the key, the
  pattern facets of the schema type of the target are used (all restriction steps). The schema must be compiled
  with the documentation kept, which the XMLPerm XSD classes and the command line client do.
* Patterns of more than one restriction step (a type that restricts another type with a pattern) can only come
  from the schema - all steps must match, while the `pattern` keys state the alternatives of one step.
* Every value is verified with the XSD pattern matcher of phoxtrot, so violating values are known to be invalid -
  except values that whitespace normalisation could change.
* Unicode categories and blocks are approximated; a pattern whose characters cannot be found creates fewer
  values.""",
[("pattern", "The pattern comes from the schema:"),
 ("pattern-params", "The pattern as parameter, without a schema. The violations are known to be invalid, because the declaration states the pattern:")]),

("regex",
"""Replaces matches of regular expressions in the character content, written like in sed:
`/pattern/replacement/flags`. One document per expression.""",
"""* The first character is the delimiter - any character that is neither a letter, a digit, whitespace nor a
  backslash. Choose one that is not in the pattern, e.g. `#[0-9]+#X#g`; `\\/` escapes the delimiter.
* Pattern and replacement use the Java syntax; `$1` refers to a group.
* Flags: `g` replaces all matches (default: the first only), `i` ignores the case, `m` lets `^`/`$` match at line
  breaks, `s` lets `.` match line breaks.
* An expression that does not match the current content creates no document and a warning.""",
[("regex", "The third expression does not match and creates the warning `The expression '/X/Y/' does not match the content 'DE89 3704 0044' of element 'IBAN'`:")]),

("id-ref",
"""Breaks the identity constraints of `xs:ID` and `xs:IDREF` values: duplicate IDs, dangling references,
and values that are no NCName.""",
"""* For an ID, the duplicate is the value of another attribute or element with the same name in the document.
* For an IDREF, the dangling reference is a value that is no ID of the document.
* The kind comes from `kind` or the schema type; only then the values are known to be invalid. Without both,
  the variants of both kinds are created.""",
[("id-ref", None)]),

("fixed-default",
"""Tests the fixed and default value constraints of an attribute or of the content of an element.""",
"""* For a fixed value: the fixed value, another value (known to be invalid) and the value left out (empty content
  for an element, so that the fixed value applies; the attribute removed).
* For a default value: the default value and the value left out, so that the default applies.
* Variants equal to the current document are skipped - in the example the fixed value is already there.
* The constraints come from `fixed` and `default` or from the schema. The attribute does not need to be present.""",
[("fixed-default", "A fixed element value and an attribute with a default value from the schema:")]),
]

TEXT = [
("whitespace",
"""Adds whitespace before or after the character content, or replaces the content with whitespace. It
tests the whitespace facet of the schema type and the trimming of the processing software.""",
"""* The whitespace has the given length and cycles through the selected characters in order (space, tab,
  newline, space, tab for the default length 5), so the result is reproducible.
* `mix` is the shortcut for all three positions and the default.""",
[("whitespace", "Two spaces only - for an `xs:NCName` (whitespace collapse) leading and trailing spaces are allowed, only whitespace is not:")]),

("case",
"""Changes the character content to upper and/or lower case, using locale independent case mapping.""",
"""* A mode that does not change the content still creates a document.""",
[("case", None)]),

("chars",
"""Adds special characters to the character content or replaces the content with them. It tests escaping,
character handling and display in the processing software.""",
"""The character sets:

| Set | Characters |
|-----|------------|
| `amp`, `lt`, `gt`, `quot`, `apos` | `&`, `<`, `>`, `"`, `'` (escaped by the serialiser where needed) |
| `nbsp` | No-break space U+00A0 |
| `zwsp` | Zero width space U+200B |
| `bom` | Zero width no-break space / byte order mark U+FEFF |
| `rtl` | Right-to-left override U+202E |
| `combining` | `e` followed by the combining acute accent U+0301 |
| `latin1` | `äöüß` |
| `cjk` | `中` |
| `emoji` | 😀 U+1F600 (written as character reference, like every character outside the BMP) |

* Only characters allowed in XML 1.0 are used.""",
[("chars", "All sets as suffix (the default position):")]),

("unicode-normalization",
"""Replaces the character content with its Unicode normalisation forms NFC, NFD, NFKC and NFKD, where they
differ from the current content - e.g. `é` as one character and as `e` plus combining accent. It tests consumers
that compare strings, e.g. against code lists.""",
"""* Forms equal to the current content are skipped - here NFC.""",
[("unicode-normalization", "The content contains a composed `é` and the ligature `ﬁ`:")]),

("char-ref",
"""Writes every character of the text of an element, of a text node or of an attribute value as decimal and
as hexadecimal character reference. The content stays the same for every XML processor, so the XML Schema verdict
does not change.""",
None,
[("char-ref", None)]),

("to-cdata",
"""Turns text into a CDATA section with the same content.""",
"""* For a text node target the node is replaced. For an element target without child elements all text and
  CDATA children are replaced by one CDATA section with the whole text content.
* Content containing `]]>` is written as two adjacent CDATA sections.""",
[("to-cdata", None)]),

("to-text",
"""Turns CDATA sections into text nodes with the same content, so the special characters are escaped
instead.""",
"""* For a CDATA target the section is replaced, for an element target all its CDATA children.""",
[("to-text", None)]),

("split-cdata",
"""Splits a CDATA section into two adjacent CDATA sections. The content stays the same.""",
"""* The target is a CDATA section or an element with exactly one CDATA child.
* `at` is the number of characters in the first section; the default is the middle.""",
[("split-cdata", None)]),

("split-text",
"""Splits a text node into two parts, separated by an empty comment or a processing instruction, or
continued as CDATA section. The character content stays the same, so the XML Schema verdict does not change; it
tests consumers that read only the first text node.""",
"""* `at` is the number of characters in the first part; the default is the middle.""",
[("split-text", None)]),
]

STRUCTURE = [
("identity",
"""Creates the unchanged document (without the declarations). Useful to test the expectations on the
original document, e.g. with `schematron-valid`.""",
None,
[("identity", None)]),

("remove",
"""Removes the target element, attribute, text node, CDATA section or comment.""",
"""* An element, text node, CDATA section or comment is removed together with the whitespace directly before it,
  so no empty line remains.
* The root element cannot be removed.
* The mutator does not know whether the target is required, so it derives no expectation. Declare it, e.g.
  `<?xmlperm mutator="remove" schema-invalid?>` for a required element. The
  [[Schema Coverage]] generator does that for required attributes.""",
[("remove", "A required element, an optional element and a required attribute:")]),

("empty",
"""Removes all content of an element, or sets the content of an attribute, text node, CDATA section or
comment to the empty string.""",
"""* With `remove-attributes="true"` the attributes of an element are removed as well (namespace declarations are
  kept).
* An empty CDATA section is not written by the serialiser.""",
[("empty", None)]),

("insert",
"""Inserts XML fragments relative to the target, or adds a missing attribute.""",
"""* For an element, text node, CDATA section or comment target, the fragments of `xml` are inserted `before` or
  `after` the target (default `after`), or as `first-child` or `last-child` of an element. One document per
  fragment and position.
* For `before` and `after`, the whitespace before the target is copied, so the indentation is kept.
* For an attribute target, the attribute must not exist yet. It is added with each `value` (default: the empty
  string).
* Fragments may use all namespace prefixes in scope at the declaration. Characters like `<` are written
  literally in the declaration (processing instructions know no entities). Nothing can be inserted before or
  after the root element.""",
[("insert", "An element fragment at all positions:"),
 ("insert-attribute", "A missing attribute (the `attribute` key names an attribute that does not exist yet):")]),

("replace",
"""Replaces the target node with an XML fragment, one document per fragment.""",
"""* The root element can only be replaced by a fragment with exactly one element and no text.""",
[("replace", None)]),

("duplicate",
"""Inserts copies of the target element or comment directly after it, one document per count.""",
"""* Each copy is preceded by a copy of the whitespace before the target, so the indentation is kept.
* The root element cannot be duplicated.
* To test cardinalities, [`occurrence`](#occurrence) is usually the better choice: it knows the limits and
  derives the expectation.""",
[("duplicate", "With `maxOccurs=\"2\"`:")]),

("occurrence",
"""Changes the number of sibling elements with the name of the target element (same namespace and local
name, same parent) to the values around minOccurs and maxOccurs and to given counts.""",
"""* The counts are min - 1 (if not negative) and min, max and max + 1, and those of `counts`.
* Elements are removed from the end; new ones are copies of the last element, inserted after it with its
  indentation.
* Counts below `min` or above `max` are known to be invalid.
* Without `min` and `max`, minOccurs and maxOccurs come from the schema - only if they are known exactly: when
  every enclosing group occurs once and is no choice with alternatives.
* Not for the root element.""",
[("occurrence", "The limits come from the schema (`minOccurs=\"1\" maxOccurs=\"3\"`):")]),

("move",
"""Moves the target element to another position among its sibling elements.""",
"""* Positions: `first` (before the first sibling element), `last` (after the last one), `before-previous` (swap
  with the previous sibling element) and `after-next` (swap with the next one).
* Without `position`, all positions that change the document are used; an explicitly requested position that
  does not change it is an error.
* The element is moved together with its unit: the whitespace, comments and processing instructions directly
  before it.""",
[("move", None)]),

("reorder",
"""Changes the order of the child elements of the target element. The original order is never created.""",
"""* Modes: `all` (default) creates all permutations in lexicographic order, at most `max` (default 100, a warning
  is reported if there are more); `reverse` only the reversed order; `random` `count` distinct random
  permutations (reproducible via the seed).
* Each child element is moved together with its unit (the whitespace, comments and processing instructions
  directly before it).
* The target must have at least two child elements and no text content other than whitespace.""",
[("reorder", "The declaration before the root element targets the root element. The variant names list the original positions:")]),

("wrap",
"""Wraps the target element in a new element, one document per name.""",
"""* An unprefixed name is in the default namespace in scope at the declaration; a prefix must be bound there.""",
[("wrap", None)]),

("unwrap",
"""Replaces the target element with its child nodes: the tags and attributes disappear, the content stays.""",
"""* The root element cannot be unwrapped.""",
[("unwrap", None)]),

("nesting",
"""Wraps the target element in many nested elements, to test the depth limits of parsers, validators and
other processors.""",
"""* At most 2000 levels per variant.""",
[("nesting", "A small depth for the example - the defaults are 10, 100 and 1000:")]),

("alternative",
"""Replaces the target element with the XML fragment in each of its child comments, one document per
comment. The alternatives are kept in the base document as comments, where they do no harm.""",
"""* The root element can only be replaced by a fragment with exactly one element.""",
[("alternative", None)]),

("rename",
"""Changes the name and/or the namespace of the target element or attribute.""",
"""* One document per new name, per new namespace, and one for `no-namespace`.
* A new name is resolved like in XML: a prefix must be bound at the declaration, an unprefixed element name is in
  the default namespace in scope, an unprefixed attribute name has no namespace.
* A new namespace keeps the qualified name; an unprefixed attribute gets a generated prefix, because only
  unprefixed attributes have no namespace. The namespace declarations are added as needed.""",
[("rename", None)]),
]

NAMESPACES = [
("namespace",
"""Writes the namespace of the target element differently without changing its expanded name, and, as
counterpart, moves it into another namespace.""",
"""* Variants with the same expanded name: another prefix, the default namespace instead of a prefix (or a prefix
  instead of the default namespace), the declaration moved to the root element (if it is not declared there).
* The counterpart: the namespace URI with a trailing `/`, or `urn:xmlperm:other` for an element without
  namespace.
* The serialiser declares namespaces as needed, so all other names keep their namespaces.""",
[("namespace", None)]),

("nil",
"""Adds `xsi:nil` to the target element: `true` without content, `true` with the content kept and
`false`.""",
"""* `true` with content is always invalid - a nilled element must be empty.
* Whether the element is nillable comes from `nillable` or the schema. For a non-nillable element every variant
  is known to be invalid, for a nillable one with a fixed value the nilled empty element too.
* The fixed value is only known from the schema - without it, the nilled empty element of a nillable element with
  a fixed value is not known to be invalid.
* The `xsi` namespace is declared if needed.""",
[("nil", "A nillable and a non-nillable element:")]),

("xsi-type",
"""Sets `xsi:type` on the target element to given types and to an unknown type, and removes an existing
`xsi:type`.""",
"""* Type names are qualified names, resolved with the namespaces in scope at the declaration; their prefixes are
  declared on the element if needed.
* Without `types`, the types come from the schema type hierarchy of the declared element type: the global derived
  types, and the base types and abstract derived types, which are known to be invalid. Built-in base types such
  as `xs:anyType` are not listed.
* The unknown type is known to be invalid for an element the schema declares.
* **Needs an XML Schema** for its main purpose: without a schema there is no type hierarchy, so only the given
  `types` and the unknown type are created, and none of them is known to be invalid. No parameter can state the
  base and abstract types instead. With `types` the mutator works without a schema, but derives no expectation -
  declare it with `schema-valid` / `schema-invalid`.""",
[("xsi-type", "The types come from the schema - `TaxParty` extends `Party`, `AbstractParty` is abstract:"),
 ("xsi-type-params", "Given types, without a schema:")]),

("xml-attributes",
"""Adds the attributes of the XML namespace that XML allows on every element - `xml:lang`, `xml:space`,
`xml:base` and `xml:id` - or removes them if present. Strict schemas often do not allow them.""",
None,
[("xml-attributes", None)]),

("attribute-order",
"""Writes the attributes of the target element in reverse and in a random order. The order of attributes
has no meaning in XML, so the document stays the same for every XML processor; it tests consumers, signatures
and comparisons that depend on the order.""",
"""* Namespace declarations keep their place.
* The random order is reproducible via the seed.""",
[("attribute-order", None)]),
]

DOCUMENT = [
("xml-declaration",
"""Writes the XML declaration differently: none at all, without encoding, with single quotes, with
`standalone="yes"` and `standalone="no"`, and with `version="1.1"`. The content stays the same.""",
"""* The target must be the root element, e.g. with a declaration directly before it.""",
[("xml-declaration", None)]),

("encoding",
"""Writes the whole document in another character encoding.""",
"""| Encoding | Bytes |
|----------|-------|
| `utf-16` | UTF-16 with byte order mark |
| `utf-16le` | UTF-16LE without byte order mark |
| `utf-8-bom` | UTF-8 with byte order mark |
| `iso-8859-1` | ISO-8859-1, other characters as character references |
| `us-ascii` | US-ASCII, other characters as character references |
| `wrong-declaration` | UTF-8 bytes declared as ISO-8859-1 (only for documents with non-ASCII characters) |

* The target must be the root element.
* An encoding that cannot represent a character of a name, comment, processing instruction or CDATA section
  (where no character reference is possible) is skipped with a warning.
* The content stays the same, except for the wrong declaration.
* Validators and the command line client decode the created bytes according to their encoding.""",
[("encoding", "The documents as a parser decodes them (`wrong-declaration` shows how a consumer that trusts the declaration reads the UTF-8 bytes):")]),

("doctype",
"""Adds a document type declaration, to test that consumers reject DTDs (most e-invoicing profiles forbid
them) and do not resolve external entities.""",
"""* The payloads are static and harmless: external identifiers are unresolvable `urn:xmlperm:...` URNs (no network
  access), and there are no entity expansion bombs.
* The target must be the root element.
* XMLPerm itself does not accept a `DOCTYPE` in its input.""",
[("doctype", "Only the start of each document is shown:")]),
]

PAGES = [
("Mutators-Values.md", "Value Mutators",
"""These mutators replace the character content of a target - the text of an element without child elements, an
attribute value, or the data of a text node, CDATA section or comment - with values that test data types,
facets and code lists. Most of them know which of their values are invalid and derive the XML Schema expectation
(see [[Expectations and Validation]]); with an XML Schema they take the type and the facets from the schema.""",
VALUES),
("Mutators-Text.md", "Text Mutators",
"""These mutators change how character content is written - whitespace, case, special characters, Unicode
normalisation, character references and CDATA sections. Many of them keep the content the same for every XML
processor and test the robustness of the consuming software.""",
TEXT),
("Mutators-Structure.md", "Structure Mutators",
"""These mutators change the element structure of a document: they remove, insert, copy, move, reorder, wrap and
rename nodes.""",
STRUCTURE),
("Mutators-Namespaces-and-Attributes.md", "Namespace and Attribute Mutators",
"""These mutators work with namespaces, the attributes of the XML Schema instance namespace (`xsi:nil`,
`xsi:type`), the attributes of the XML namespace and the attribute order.""",
NAMESPACES),
("Mutators-Document.md", "Document Mutators",
"""These mutators change how the whole document is written: the XML declaration, the character encoding and a
document type declaration. Their target must be the root element, so the declaration is usually placed directly
before it.""",
DOCUMENT),
]
