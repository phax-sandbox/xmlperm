# XMLPerm

XMLPerm - **XML** **Perm**utations

> **Disclaimer:** this project is experimental and not yet ready for production usage. APIs, the declaration
> notation and the output may still change without notice.

A Java library to create mutated variants of XML documents for testing XML Schemas, Schematron
rules and XML processing software. The mutations are declared directly in the XML document with
processing instructions, in a notation compatible with [xml-mutate](https://github.com/itplr-kosit/xml-mutate).

Mutations can be applied to elements, attributes, text nodes, CDATA sections and comments.

The full documentation, with a description and examples of every mutator, is in the
**[Wiki](https://github.com/phax/xmlperm/wiki)**:

* [Getting Started](https://github.com/phax/xmlperm/wiki/Getting-Started)
* [Declaration Notation](https://github.com/phax/xmlperm/wiki/Declaration-Notation)
* [Mutators](https://github.com/phax/xmlperm/wiki/Mutators)
* [Expectations and Validation](https://github.com/phax/xmlperm/wiki/Expectations-and-Validation)
* [Schema Coverage](https://github.com/phax/xmlperm/wiki/Schema-Coverage)
* [Command Line Client](https://github.com/phax/xmlperm/wiki/Command-Line-Client)

## Example

```xml
<?xml version="1.0" encoding="UTF-8"?>
<Invoice xmlns:cbc="urn:cbc">
  <?xmlperm mutator="values" values="EUR, USD, XXX" attribute="currencyID" description="Currencies"?>
  <cbc:Amount currencyID="EUR">100.00</cbc:Amount>
  <?xmlperm mutator="remove" schema-invalid?>
  <cbc:Note>Hello</cbc:Note>
</Invoice>
```

This creates four documents: three with a different `currencyID` and one without the `cbc:Note`.
Each generated document contains exactly one mutation and none of the declarations.

## Modules

* **`ph-xmlperm-bom`** - the Bill of Materials (BOM) that contains the versions of all XMLPerm artifacts for use in `<dependencyManagement>`.
* **`ph-xmlperm-api`** - the mutation model and the mutator SPI (`IMutatorSpi`, `IMutationTarget`, `IMutationVariant`, `IMutationContext`, `MutationParameters`).
* **`ph-xmlperm-core`** - the declaration parser, the target resolution, all built-in mutators and the engine (`XmlPermEngine`).
* **`ph-xmlperm-xsd`** - optional XML Schema validation of the generated documents against their declared expectations, with the native XSD 1.0/1.1 validator of [phoxtrot](https://github.com/phax/phoxtrot) (`XmlPermXsdValidator`), and the schema types of the targets for mutators such as `number` (`XmlPermXsdTypeSource`).
* **`ph-xmlperm-coverage`** - creates the mutation declarations that cover the checks of an XML Schema for an instance (`XmlPermCoverageGenerator`, see "Schema coverage").
* **`ph-xmlperm-schematron-coverage`** - adds the rules of Schematrons to the schema coverage: declarations with the IDs of the rules their documents must fire or must not fire, each confirmed by running the Schematron, and the coverage of every rule (`XmlPermSchematronCoverageGenerator`, see "Schematron coverage").
* **`ph-xmlperm-schematron`** - optional Schematron validation of the generated documents against their declared rule expectations (`XmlPermSchematronValidator`). It depends only on the ph-schematron API: the application chooses the conversion and the XSLT processor (see "Schematron validation").
* **`ph-xmlperm-genericode`** - genericode 1.0 code lists for the `enumeration` mutator, read with [ph-genericode](https://github.com/phax/ph-genericode) (`GenericodeCodeListLoader`). It needs a JAXB runtime (e.g. `com.sun.xml.bind:jaxb-impl`), which the application provides.
* **`ph-xmlperm-report`** - the report of a run (settings, seeds, declarations, documents, expectations, validation results) and its JSON and XML writers (`XmlPermReport`, XML Schema `schemas/xmlperm-report-1.xsd`).
* **`ph-xmlperm-cli`** - the command line client (an executable JAR, not part of the BOM).

## Declaration notation

A mutation declaration is a processing instruction with the target `xmlperm`, or `xmute` (same syntax,
compatible with xml-mutate). Its data is a list of `key="value"` pairs and bare flag keys:

```xml
<?xmlperm mutator="empty" description="Empty name" schema-valid schematron-invalid="BR-DE-5"?>
```

* Keys are case insensitive; some keys may be repeated (e.g. `attribute="a" attribute="b"`).
* Values are enclosed in double or single quotes. There are no escape sequences - a value containing
  a double quote uses single quotes. Characters like `<` and `&` are written literally.
* Whitespace around `=` is allowed.
* List values (e.g. of `values`) are separated by commas. `values` has a `separator` key for values
  that contain commas themselves: `values="1,5|2,5" separator="|"`.

### Document declaration

Settings for the whole document are given in an optional document declaration before the root
element:

```xml
<?xmlperm notation="xmlperm" seed="4711" xpath-version="3.1"?>
<Invoice>
  ...
</Invoice>
```

| Key | Description |
|-----|-------------|
| `notation` | `xmlperm` or `xmute`. Only declarations with that target are processed; processing instructions with the other target stay unchanged in the generated documents. Without it, both targets are processed, but a document must not use both |
| `seed` | The seed for random values (an integer). A seed set by the caller (`--seed`, `XmlPermSettings.setSeed`) overrides it |
| `xpath-version` | The version of the `xpath` expressions of the document: `1.0` (default) or `3.1`. XPath 3.1 is evaluated with phoxtrot (`XmlPermXPath31Evaluator` in `ph-xmlperm-xsd`, always available in the command line client) |
| `generated-from` | Where the declarations of the document were generated from, e.g. the XML Schema files of the schema coverage (`generated-from="invoice.xsd"`). Information only, no effect on the processing |

* All keys are optional, but at least one is needed - a processing instruction with `notation`,
  `seed`, `xpath-version` or `generated-from` is the document declaration. Other keys are not allowed.
* It must be placed before the root element and appear at most once. It is removed from the
  generated documents.

Common keys, valid for every mutator:

| Key | Description |
|-----|-------------|
| `mutator` | Required. The name of the mutator (case insensitive) |
| `id` | Optional user defined ID |
| `description` | Optional description |
| `tags` | Optional tags |
| `xpath` | XPath expression selecting the targets, XPath 1.0 or 3.1 depending on `xpath-version` of the document declaration (see below) |
| `node` | Kind of the next sibling to select: `element` (default), `text`, `cdata` or `comment` |
| `attribute` | Attribute name(s) on the selected element(s). May be repeated |
| `recompute-xpath`, `recompute-value` | After the mutation, write the string value of `recompute-value` to the elements or attributes `recompute-xpath` selects - e.g. a total recomputed from changed amounts. Both are evaluated on the mutated document with the parent of the declaration as context node, in the XPath version of the document (`$pi` is not available). Always a pair: each `recompute-xpath` must be followed directly by its `recompute-value` (no other key in between, both with a value). Pairs may be repeated and are applied in order, so a later pair sees the earlier values. Errors (no node selected, an element with child elements, not exactly one value) are found during the analysis |
| `variants` | Only create the variant of this name - the names the mutator gives its variants, as listed in the report, e.g. `variants="count 0"`. May be repeated, one name per key (names may contain commas). A name the mutator does not create is an error |
| `schema-valid`, `schema-invalid` | Expected XML Schema validation result (see "XML Schema validation") |
| `schematron-valid`, `schematron-invalid` | Schematron rule IDs, separated by whitespace, that must not fire / must fire, e.g. `schematron-invalid="BR-DE-5 BR-DE-6"` (see "Schematron validation") |
| `schematron-unchanged` | Flag: exactly the Schematron rules that fire for the document without mutations must fire - for mutations that only change how the content is written (`encoding`, `char-ref`, ...); cannot be combined with `schematron-valid`/`schematron-invalid` |

### Files referenced by declarations

Some keys reference files, e.g. `genericode` of the `enumeration` mutator. A relative path is resolved
against the folder of the input document, then against the resource folders of the settings
(`XmlPermSettings.addResourceDirectory`, CLI `--resource-dir`); an absolute path is accepted only
inside one of these folders. The real path of the file (after symbolic links) must stay inside the
folder, so a document cannot read arbitrary files. An input given as bytes without a path can only
use the resource folders.

### Target selection

* Without `xpath`, the target is the first following sibling of the declaration of the kind given
  by `node`: by default the next element; with `node="text"` the next text node that is not only
  whitespace; with `node="cdata"` the next CDATA section; with `node="comment"` the next comment.
* With `xpath`, the expression is evaluated with the parent of the declaration as context node (the
  document for a declaration outside the root element). The variable `$pi` refers to the
  declaration itself, e.g. `xpath="$pi/following-sibling::*[2]"`. Prefixes are resolved with the
  namespace declarations in scope at the declaration. XPath 1.0 has no default namespace; with
  `xpath-version="3.1"` the default namespace in scope is used for unprefixed element names (like
  `xpath-default-namespace` in XSLT), and all XPath 3.1 functions and expressions are available,
  e.g. `xpath="b[xs:integer(@n) gt 10]"`. Functions that read resources, like `doc()`, find
  nothing. XPath 3.1 sees adjacent text and CDATA nodes as one text node; it selects the first of
  them. Each
  selected node is a separate target; it must be an element, attribute, text node, CDATA section or
  comment.
* With `attribute`, the targets are the attributes of that name on the selected element(s). An
  unprefixed name means an attribute without namespace. The attribute must exist, except for the
  `insert` mutator.

### Generated documents

Each variant creates one document. The declarations are removed from all generated documents,
together with the whitespace directly before them. In single mode (default) each document contains
exactly one mutation and the suggested file name is `<base>-<declaration>-<variant>.xml` with
1-based numbers. In combine mode the cartesian product of the variants of all declarations is
created (with a configurable limit) and the file name is `<base>-c<index>.xml`.

A declaration with `recompute-xpath`/`recompute-value` keeps the values that depend on its target
consistent: an amount changed and its total recomputed is the document where an arithmetic rule must
*not* fire, next to the plain change where it must:

```xml
<?xmlperm mutator="values" values="1500.00"
  recompute-xpath="../cac:LegalMonetaryTotal/cbc:LineExtensionAmount"
  recompute-value="sum(../cac:InvoiceLine/cbc:LineExtensionAmount)"
  schematron-valid="BR-CO-10" schematron-invalid="BR-CO-13"?>
<cbc:LineExtensionAmount currencyID="DKK">1000.00</cbc:LineExtensionAmount>
```

In combine mode the values are recomputed after all variants were applied, in the order of the
declarations; a recompute error there stops the generation. The variant name stays the same; the
report lists the recomputed values.

Random values (mutators `length` and `reorder`) are created with a seeded random generator, so
repeated runs create the same documents. The seed is the one set by the caller, else the `seed` of
the document declaration, else 0.

## Mutators

"Character content" is the text content of an element without child elements, the value of an
attribute, or the data of a text node, CDATA section or comment.

| Mutator (aliases) | Targets | Parameters | Variants |
|-------------------|---------|------------|----------|
| `identity` (`noop`) | all | - | The unchanged document |
| `doctype` | root element | `payloads` (`doctype`, `internal-subset`, `internal-entity`, `external-entity`, `external-dtd`, `parameter-entity`; default all) | A document type declaration, to test that consumers reject DTDs and do not resolve external entities. Static, harmless payloads: external identifiers are unresolvable `urn:xmlperm:...` URNs (no network access), no entity expansion bombs |
| `xml-declaration` | root element | - | The XML declaration written differently: none, without encoding, with single quotes, `standalone="yes"`/`"no"`, `version="1.1"` |
| `encoding` | root element | `encodings` (`utf-16`, `utf-16le`, `utf-8-bom`, `iso-8859-1`, `us-ascii`, `wrong-declaration`; default all) | The whole document in another encoding: UTF-16 with byte order mark, UTF-16LE without, UTF-8 with byte order mark, ISO-8859-1 and US-ASCII (other characters as character references), UTF-8 bytes declared as ISO-8859-1 (only with non-ASCII characters). An encoding that cannot represent a character of a name, comment, processing instruction or CDATA section is skipped |
| `remove` | all | - | The target is removed (with the whitespace before it). Not for the root element |
| `empty` | all | `remove-attributes` | All children of an element are removed (optionally its attributes too); other targets get empty content |
| `values` (`code`, `text`) | character content | `values` (required), `separator` (default `,`), `trim` (default `true`) | One per value |
| `whitespace` | character content | `position` (`prefix`, `suffix`, `replace`, `mix` = all, default), `list` (`space`, `tab`, `newline`; default all), `length` (default 5) | One per position |
| `length` | character content | `lengths`, `min-length`, `max-length` (default: the length facets of an atomic string schema type), `charset` (`alpha`, `alnum` default, `numeric`) | Random text of each length, plus min-1, min, max, max+1 |
| `number` | character content | `mode` (`boundary`, `precision`, `lexical`, `invalid`, `relative`; default all applicable), `type` (`decimal` default, `integer`, `double`), `min-inclusive`, `max-inclusive`, `min-exclusive`, `max-exclusive`, `total-digits`, `fraction-digits` | See below |
| `regex` | character content | `expression` (required, repeatable): `/pattern/replacement/flags` | One per expression that matches (see below) |
| `pattern` (in `ph-xmlperm-xsd`) | character content | `pattern` (repeatable, alternatives; default: the pattern facets of the schema type), `mode` (`match`, `violate`; default both) | Values matching and violating XSD patterns (see below) |
| `boolean` | character content | `mode` (`lexical`, `negated`, `invalid`; default all) | The other spelling of the value (`true`/`1`), the negated value in the same spelling, and invalid values (`TRUE`, `yes`, `on`, `t`, `01`, `2`, empty, ...), which are known to be invalid unless the schema type is not boolean |
| `enumeration` (`codelist`) | character content | `codes`, or `genericode` (a genericode 1.0 file, see "Files referenced by declarations") with `column` (default: the first key column); default: the enumeration of the schema type; `separator` (default `,`), `mode` (`valid`, `invalid`; default both), `max` (default 10) | Other codes of the code list (up to `max`: the first, the last and random ones), and values derived from a code that are not in the list (other case, one character changed, truncated, extended, empty, a placeholder) - known to be invalid for string based types; stated codes count as strings unless the schema type of the target is not string based |
| `fixed-default` | element, attribute (may be absent) | `fixed`, `default` (default: from the schema) | For a fixed value: the fixed value, another value (known to be invalid) and the value left out; for a default value: the default value and the value left out, so that the default applies |
| `datetime` | character content | `mode` (`boundary`, `lexical`, `timezone`, `invalid`, `relative`; default all applicable), `type` (`date`, `dateTime`, `time`, `gYear`, `gYearMonth`; default: schema type, else guessed), `min-inclusive`, `max-inclusive`, `min-exclusive`, `max-exclusive`, `explicit-timezone` (`required`, `prohibited`, `optional`; default: from the schema) | See below |
| `id-ref` | attribute, element | `kind` (`id`, `idref`; default: from the schema type, else both) | For an ID a duplicate (the value of another attribute or element of the same name), for an IDREF a dangling reference, for both values that are no NCName - known to be invalid when the kind is stated |
| `unicode-normalization` | character content | - | The content in the Unicode normalisation forms NFD, NFC, NFKD and NFKC, where they differ from it (e.g. `é` composed and decomposed) |
| `char-ref` | element, text, attribute | - | Every character of the text or attribute value written as decimal (`&#65;`) and as hexadecimal (`&#x41;`) character reference - same content, same XML Schema verdict |
| `case` | character content | `mode` (`upper`, `lower`; default both) | One per mode |
| `chars` | character content | `set` (`amp`, `lt`, `gt`, `quot`, `apos`, `nbsp`, `zwsp`, `bom`, `rtl`, `combining`, `latin1`, `cjk`, `emoji`; default all), `position` (`prefix`, `suffix` default, `replace`) | One per set and position |
| `to-cdata` | element, text | - | The text becomes a CDATA section |
| `to-text` | element, CDATA | - | CDATA sections become text nodes |
| `split-cdata` | element, CDATA | `at` (default: middle) | One CDATA section split into two, one per position |
| `split-text` | element, text | `at` (default: middle), `with` (`comment`, `pi`, `cdata`; default all) | The text split in two parts by an empty comment, a processing instruction `<?split?>` or continued as CDATA section - same character content, same XML Schema verdict |
| `duplicate` | element, comment | `count` (default 1) | Copies inserted after the target, one per count |
| `occurrence` | element | `min`, `max` (number or `unbounded`; default: minOccurs/maxOccurs of the element from the schema), `counts` | The number of sibling elements with the name of the target changed to min - 1, min, max, max + 1 and each count: removed from the end, or copies of the last one added after it. Counts outside min/max are known to be invalid. Not for the root element |
| `nil` | element | `nillable` (`true`/`false`; default: from the schema) | `xsi:nil="true"` without content, with the content kept (always invalid) and `xsi:nil="false"`; for a non-nillable element all are known to be invalid. The `xsi` namespace is declared if needed |
| `move` | element | `position` (`first`, `last`, `before-previous`, `after-next`; default all applicable) | The element moved among its sibling elements |
| `reorder` | element | `mode` (`all` default, `reverse`, `random`), `max` (default 100), `count` (default 10) | Permutations of the child elements, never the original order |
| `namespace` | element | - | The namespace written differently without changing the expanded name: another prefix, the default namespace instead of a prefix (or a prefix instead of the default namespace), the declaration moved to the root element; and as counterpart another namespace (URI with trailing `/`, or `urn:xmlperm:other`). The serialiser declares namespaces as needed, so all other names keep their namespaces |
| `xsi-type` | element | `types` (qualified names; default: from the schema type hierarchy - the global derived types, and the base types and abstract derived types, which are known to be invalid) | `xsi:type` set to each given type and to an unknown type (known to be invalid for an element the schema declares), and an existing `xsi:type` removed. Prefixes are declared on the element if needed. Needs an XML Schema for the type hierarchy and for any derived expectation; with `types` only, no variant is known to be invalid |
| `attribute-order` | element | - | The attributes written in reverse and in a random order (meaningless in XML, but relevant for signatures and comparisons); namespace declarations keep their place |
| `xml-attributes` | element | `attributes` (`lang`, `space`, `base`, `id`; default all) | `xml:lang`, `xml:space`, `xml:base` and `xml:id` added (or removed if present) - allowed by XML on every element, often not by strict schemas |
| `rename` | element, attribute | `name`, `namespace`, `no-namespace` | One per name, per namespace, and one without namespace |
| `insert` (`add`) | all | `xml`, `position` (`before`, `after` default, `first-child`, `last-child`), `value` | One per fragment and position; for a missing attribute one per value |
| `replace` | element, text, CDATA, comment | `xml` (required) | The target replaced by each fragment |
| `wrap` | element | `name` (required) | The element wrapped in a new element, one per name |
| `nesting` | element | `depths` (default 10, 100, 1000; at most 2000), `name` (default `nest`) | The element wrapped in that many nested elements, to test depth limits |
| `unwrap` | element | - | The element replaced by its content. Not for the root element |
| `alternative` | element | - | The element replaced by the XML fragment in each of its child comments |

Notes:

* `move` and `reorder` move an element together with its unit: the whitespace, comments and
  processing instructions directly before it. `reorder` requires an element without text content.
* `duplicate`, `insert` (`before`/`after`) copy the whitespace before the target, so that the
  indentation is kept.
* `number` creates these variants, skipping values equal to the current content or to an earlier
  variant:
  * `boundary` (needs a limit): each limit and the next value beyond it (inclusive limits) or
    inside it (exclusive limits), one unit of the last fraction digit away (`fraction-digits`, else
    the scale of the limit); for `double` also `-INF`, `INF` and `NaN`
  * `precision` (needs `total-digits` or `fraction-digits`): values with exactly the allowed and
    with one more fraction digit and total digit
  * `lexical`: the current value spelled differently - leading zeros, `+`, `-0`, trailing zeros,
    `.5`, `5.`, and for `double` the exponent forms
  * `invalid`: values that are no number of the type, e.g. `1,5`, `1,000`, `0x1A`, non-ASCII
    digits, the empty string, and type specific ones such as `1E3` for `decimal`
  * `relative`: the current value plus one, minus one, times ten, negated, and zero

  `precision`, `lexical` and `relative` need a current value that is a number of the type
  (surrounding whitespace is ignored); requesting `boundary` or `precision` without the keys they
  need is an error, with the default modes they are skipped.

  With an XML Schema (`--xsd`, or an `ISchemaTypeSource` in the settings) the type, the bounds and the
  digit facets come from the type that governs the target, including the bounds of built-in types
  such as `xs:byte` or `xs:positiveInteger`. Parameters win: `type` replaces the schema type, and a
  bound parameter replaces the schema bounds of its side (lower or upper). For a target whose
  schema type is not numeric a warning is reported and only the parameters are used.
* `datetime` creates, for `xs:date`, `xs:dateTime`, `xs:time`, `xs:gYear` and `xs:gYearMonth`:
  `boundary` - each limit and the next value beyond (inclusive) or inside (exclusive) it, one day,
  second, year or month away, with the timezone form of the limit; `lexical` - the same value
  spelled differently (`Z` and `+00:00`, fractional seconds `.0`/`.000` or trailing zeros, midnight
  as `T24:00:00` of the previous day); `timezone` - the value without its timezone, or with `Z`,
  `+01:00`, `-05:00`, `+14:00` and `-14:00` added (with the XSD 1.1 facet `explicitTimezone` the
  forbidden form is known to be invalid); `invalid` - impossible dates (`2023-02-29`), out of range
  parts, missing leading zeros, other separators and formats, timezones without colon or beyond
  14:00; `relative` - plus/minus one day or second, plus one month or year, end of month, leap day,
  midnight. The type and limits come from the parameters or the schema type; without them the type
  is guessed from the current value and the invalid values are not known to be invalid.
* `regex` expressions are written like in sed: the first character is the delimiter (neither a
  letter, digit, whitespace nor backslash - choose one that is not in the pattern, e.g.
  `#[0-9]+#X#g`), `\/` escapes the delimiter. Pattern and replacement use the Java syntax (`$1`
  refers to a group). Flags: `g` replaces all matches (default: the first only), `i` ignores the
  case, `m` lets `^`/`$` match at line breaks, `s` lets `.` match line breaks. An expression that
  does not match the current content creates no variant and a warning.
* `pattern` generates values from XSD regular expressions: matching ones (shortest, typical, longest:
  repetitions at the minimum, random, at the maximum or minimum + 10) and violating ones (one
  repetition too few or too many, a character outside a class, the empty value). Several `pattern`
  keys are alternatives, like the patterns of one XSD restriction step; without the key the pattern
  facets of the schema type of the target are used (all restriction steps). Every value is verified
  with the XSD pattern matcher of phoxtrot, so violating values are known to be invalid - except
  values that whitespace normalisation could change. Unicode categories and blocks are
  approximated; a pattern whose characters cannot be found creates fewer values. The mutator is part
  of `ph-xmlperm-xsd` and available whenever that module is on the class path (always in the
  command line client).
* Qualified names in `name` (for `rename` and `wrap`) are resolved like in XML: a prefix must be
  bound at the declaration, an unprefixed element name is in the default namespace in scope, an
  unprefixed attribute name has no namespace.
* XML fragments (`xml`, `alternative` comments) may use all namespace prefixes in scope at the
  declaration.

## Serialisation

Documents are parsed once into a DOM and written with an own serialiser that writes the DOM
directly as UTF-8. Its output is the same as the one of the JDK identity transformer, at about twice
the speed. The output is UTF-8 with the declaration `<?xml version="1.0" encoding="UTF-8"?>`, and
every top-level node on its own line. Everything inside the root element - including indentation -
is kept, except what the DOM does not preserve: attribute quotes become double quotes, attributes
may be reordered, empty elements are written as `<x/>`, character and entity references are written
as characters (escaped where needed; U+007F to U+009F and characters outside the BMP as decimal
character references), and an empty CDATA section is not written. Missing namespace declarations of
mutated nodes are added. A `DOCTYPE` is not allowed in the input.

## Usage

```java
final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSeed (42));
final XmlPermAnalysis aAnalysis = aEngine.analyze (Path.of ("invoice.xml"));
if (aAnalysis.hasErrors ())
  aAnalysis.getErrorList ().forEach (System.err::println);
else
  aEngine.generate (aAnalysis, aResult -> {
    try (final OutputStream aOS = Files.newOutputStream (aTargetDir.resolve (aResult.getSuggestedFilename ("invoice"))))
    {
      aResult.writeTo (aOS);
    }
  });
```

The documents are created one by one and passed to the consumer, together with information about
the applied mutation(s). The consumer can write them, validate them or keep the DOM.

Custom mutators implement `IMutatorSpi` and are registered via
`META-INF/services/com.helger.xmlperm.api.IMutatorSpi`.

## XML Schema validation

The flags `schema-valid` and `schema-invalid` declare whether a document with this mutation is
expected to be valid against the XML Schema. They apply to all variants of the declaration.

A declaration without either flag gets an expectation per variant where the mutator can prove one:
"invalid" for a variant that violates a constraint the declaration states or the schema type of
the target defines - `number` values beyond a bound, an exclusive bound itself, too many digits,
lexically invalid values of a stated `type`; `length` values shorter than `min-length` or longer
than `max-length`. Mutators never derive "valid", because constraints they do not know (patterns,
enumerations, assertions) may still apply; all other variants have no expectation. So a single
`number` declaration covers both sides of a bound, without splitting it.

In combine mode a document is expected to be invalid if at least one of its mutations expects
invalid, valid if all of its mutations expect valid, and has no expectation otherwise.

The module `ph-xmlperm-xsd` validates each generated document - exactly the serialised bytes that are
written - with the native validator of phoxtrot (XSD 1.0 or 1.1, all errors reported) and compares
the result with the expectation:

```java
final XmlPermXsdValidator aValidator = XmlPermXsdValidator.createFromFiles (List.of (Path.of ("invoice.xsd")),
                                                                           EXsdVersion.V10);
aEngine.generate (aAnalysis, aResult -> {
  final XsdCheckResult aCheck = aValidator.check (aResult);
  if (!aCheck.isExpectationMet ())
    System.err.println (aResult.getSuggestedFilename ("invoice") + ": " + aCheck.verdict () + " " + aCheck.errors ());
});
```

The validator is thread-safe and compiles the schema once. Referenced schema documents
(`xs:include`, `xs:import`) are read from local files only; `xsi:schemaLocation` hints of the
documents are ignored. If the validator cannot decide because a construct is not implemented, the
verdict is `NO_VERDICT`, which only meets an unspecified expectation. `checkBaseDocument` validates
the input without mutations (and without declarations), which is expected to be valid.

## Schema coverage

Instead of writing declarations by hand, `ph-xmlperm-coverage` creates them from an XML Schema: it
assesses a (valid) instance with the schema and inserts before every element the declarations that test
what the schema says about it:

| Schema information | Declaration |
|--------------------|-------------|
| minOccurs/maxOccurs of the element (once per group of same-named siblings) | `occurrence` |
| `nillable="true"` | `nil` |
| fixed or default value of the element or of an attribute (also of absent attributes) | `fixed-default` |
| numeric simple type | `number` |
| `xs:date`, `xs:dateTime`, `xs:time`, `xs:gYear`, `xs:gYearMonth` | `datetime` |
| `xs:boolean` | `boolean` |
| `xs:ID`, `xs:IDREF` | `id-ref` |
| named element type with derived types or base types in the schema | `xsi-type` |
| enumeration | `enumeration` |
| pattern facets | `pattern` |
| length facets of a string type | `length` |
| required attribute | `remove` with `schema-invalid` |

The value mutators apply to the simple content of an element and to every attribute. The generated
declarations carry an `id` (`coverage-1`, ...) and use the processing instruction target of existing
declarations (`xmlperm` if there are none), so existing declarations stay valid.

What the schema says is written into the declarations as parameters - `min`/`max` of `occurrence`,
`nillable`, `fixed`/`default`, `type`, bounds and digits of `number` and `datetime`, `kind` of `id-ref`,
`min-length`/`max-length`, the `codes` of an enumeration and the `pattern`s - and the `description`
names the schema type. So the document shows what is tested, and it creates the same documents with
the same expectations when it is run without the schema. Where a parameter cannot state it, the
description ends with "needs the schema": `xsi-type` (base and abstract types are only known to be
invalid from the schema), patterns of more than one restriction step, enumerations of non-string
types, and a nillable element with a fixed value. The schema files are named in the document
declaration (`<?xmlperm generated-from="invoice.xsd"?>`). The result can be run
directly with the same schema: the mutators derive which variants are invalid, and the validation
confirms them. Attributes whose namespace prefix is declared on the element itself cannot be addressed
by a declaration before it and are reported as not covered.

```bash
java -jar ph-xmlperm-cli-x.y.z-shaded.jar coverage --xsd invoice.xsd -o invoice-covered.xml invoice.xml
java -jar ph-xmlperm-cli-x.y.z-shaded.jar check --xsd invoice.xsd invoice-covered.xml
```

### Schematron coverage

`ph-xmlperm-schematron-coverage` adds the rules of Schematrons (`coverage --xsd ... --sch ...`). An XML
Schema is required: the Schematron expects schema-valid input, and mutations the schema coverage already
creates are not created a second time. The input must not fire any rule of the Schematron; a rule that
fires for it is reported and not covered.

1. The Schematron is read with the ph-schematron object model and preprocessed; for every assertion
   the context of its rule is evaluated on the instance (XPath 3.1 with phoxtrot; only the first
   matching rule of a pattern counts).
2. From the test, mutations are derived at the first context node - for these forms:

   | Test | Mutations | Claim |
   |------|-----------|-------|
   | `exists(p)`, `p` | `remove` of the node and of its ancestors below the context | fires |
   | `normalize-space(p) != ''` | as above, and `empty` | fires |
   | `count(p) <= n` (`<`, `=`) | `duplicate` to one more than allowed (`=`: also one less) | fires |
   | `contains(' A B ', concat(' ', normalize-space(p), ' '))` (with or without the guard `not(contains(normalize-space(p), ' '))`) | `values` with codes of the list; `values` with values derived from the current code that are not in the list, and `empty` | must not fire / fires |
   | `string-length(substring-after(p, '.')) <= n` | the value with one decimal too many (trailing zeros) | fires |
   | `p >= n` (`>`, `<=`, `<`), also `xs:decimal(p) >= n` | the value beyond the limit / at the limit | fires / must not fire |
   | `not(p)` (child element steps, unions `(a\|b)`, a leading `//`, a final `@a`) | `insert` of the missing rest of the path at its deepest existing element, built from the XML Schema, or of the missing attribute | fires |
   | `xs:decimal(p) = expression` or `p = expression` - alone or as the equation of a branch `(guard and p = expression) or ...`, without variables | for the branch whose equation holds: `values` + 1 on the first number whose change changes the expression (found by trying) - as it is, and with `recompute-xpath`=`p`/`recompute-value`=the expression at the rule context (XPath 3.1) | fires / must not fire |
   | Compound: `A or B ...`, `A and B ...` (also nested, e.g. `(self::x and <code list>) or (self::y and <code list>)`) | if exactly one branch of the `or` holds for the instance: the mutations of its parts (joined with `and`) that have one of the forms above | as for the part |

   The forms are recognised in the test text; other tests, reports and tests with variables are
   reported as not supported, and so are count limits above 1000 and decimal limits above 100.
   A warning names rule IDs used by more than one assertion (fired rules are compared by ID) and
   Schematrons without assertions.

   For `not(p)` the missing elements get their smallest valid content from the XML Schema 1.0
   (`XmlPermXsdInstanceBuilder` in `ph-xmlperm-xsd`): required attributes and child elements, the first
   choice alternative that can be built, a value each simple type accepts, a member for an abstract element and
   an element of `urn:xmlperm:wildcard` for a required lax wildcard. Not supported: XML Schema 1.1, identity
   constraints, abstract complex types, path elements only allowed by substitution groups or wildcards, required
   strict wildcards, `IDREF`/`ENTITY`/`NOTATION`/`QName` values and required recursion. The resulting document is
   validated like any other, so a gap costs coverage, never a wrong claim.
3. Every document of these mutations is created and validated. A schema-invalid document gets no
   Schematron claim; a claim is only written if the Schematron confirms it. So a test that only looks
   like one of the forms creates no wrong claim.
4. A confirmed document that is byte-identical to a document of the schema coverage becomes a claim of
   that declaration: if its variants differ, the declaration is split with `variants`, e.g.
   `<?xmlperm mutator="occurrence" min="0" max="1" variants="count 0" schematron-invalid="BR-01" id="coverage-1a"?>`.
   The other documents become new declarations `sch-coverage-1`, ..., described with the message of
   the rule.

The result lists the coverage of every assertion and report: covered (with the number of documents),
no ID, fires for the input, not reachable (the context matches no node, or an earlier rule of the
pattern does), not supported, only schema-invalid documents, not confirmed (a gap of the analysis or of
the rule). The command line client prints the counts, and every rule with `-v`.

```bash
java -jar ph-xmlperm-cli-x.y.z-shaded.jar coverage --xsd invoice.xsd --sch rules.sch -o invoice-covered.xml invoice.xml
java -jar ph-xmlperm-cli-x.y.z-shaded.jar check --xsd invoice.xsd --sch rules.sch invoice-covered.xml
```

With ph-schematron 11.0.0 the SVRL that SchXslt2 writes for a fired rule with an `id` on its rule or pattern could
not be read (use `--sch-converter iso` there); XMLPerm uses 11.2.1, where this is fixed.

## Schematron validation

`schematron-invalid` lists the IDs of the Schematron rules (assertions or reports) that must fire for a
document with this mutation, `schematron-valid` the IDs that must not fire; both are separated by
whitespace (rule IDs are `xs:ID` values). Rules that are not listed may fire or not. In combine mode
the lists of all mutations of a document are joined; an ID that one mutation expects to fire is not
expected to stay silent.

The flag `schematron-unchanged` claims that exactly the rules that fire for the document without mutations fire
(compared by ID, a rule without ID by its test) - the natural claim of mutations that only change how the content
is written (`encoding`, `xml-declaration`, `char-ref`, `split-text`). It works for inputs that already fire rules,
too, and cannot be combined with `schematron-valid`/`schematron-invalid`. In combine mode a document expects it
only if all its mutations declare it; next to other mutations it adds no expectation. The validator then needs the
check of the document without mutations: `aValidator.check (aResult, aBytes, aValidator.checkBaseDocument (aAnalysis))`.

The module `ph-xmlperm-schematron` validates each generated document - the serialised bytes - with one
or more Schematrons and compares the IDs of the fired rules (failed assertions and successful reports of
the SVRL) with these expectations. It only depends on the API of
[ph-schematron](https://github.com/phax/ph-schematron) and takes ready `ISchematronResource`s, so the
application chooses the conversion (`ph-schematron-schxslt2`, `-isosch`, `-schxslt`, or `-xslt` for
precompiled XSLT) and the XSLT processor (`ph-schematron-phoxtrot` or `-saxon`). The pure engine and
the engine factory of ph-schematron are not needed - both would bring Saxon:

```java
final ISchematronResource aSch = SchematronResourceSchXslt2.builderFromFile ("rules.sch").build ();
final XmlPermSchematronValidator aValidator = new XmlPermSchematronValidator (List.of (aSch));
final SchematronCheckResult aCheck = aValidator.check (aResult, aResult.getAsBytes ());
```

A Schematron that cannot be applied to a document (e.g. a dynamic XPath error) never meets the
expectation, also for a document without Schematron expectations.

The command line client converts Schematron files with SchXslt2 (default) or the ISO skeleton and runs
them with phoxtrot; it contains no Saxon. With `--xsd` it checks only the documents that are not
invalid against the XML Schema - the Schematron expects schema-valid input, and the Schematron
expectations of a schema-invalid document are not checked. The input without mutations is validated
too, for information.

## Command line client

`ph-xmlperm-cli` builds an executable JAR (`ph-xmlperm-cli-x.y.z-shaded.jar`, Java 21):

```
java -jar ph-xmlperm-cli-x.y.z-shaded.jar <command> [options]
```

| Command | Description |
|---------|-------------|
| `generate -o DIR FILE...` | Create the documents of all inputs in `DIR` (created if needed, existing files are overwritten) together with the report `xmlperm-report.json` (see `--report-format`). Inputs must have different base names |
| `check FILE...` | Check the declarations (with `-v` each is listed with its variant count), without writing documents. With `--xsd` or `--sch` the documents are created in memory and validated. With `--report-dir DIR` the report is written to `DIR` (documents are only listed if they were validated) |
| `mutators [NAME...]` | List all or the named mutators with their targets and parameters |
| `coverage --xsd FILE [--sch FILE] -o FILE FILE` | Write the input with the declarations that cover the checks of the XML Schema and, with `--sch`, the rules of the Schematron (see "Schema coverage") |
| `help [COMMAND]` | Show the help of a command |
| `generate-completion` | Create a bash/zsh completion script |

Options of `generate` and `check`:

| Option | Description |
|--------|-------------|
| `--resource-dir DIR` | A further folder from which declarations may read files, e.g. code lists (besides the folder of each input). May be repeated |
| `--seed NUMBER` | The seed for random values. Overrides the `seed` of the document declaration (default: that seed, else 0) |
| `--combine` | Combine mode (cartesian product of the variants of all declarations) |
| `--max-combinations NUMBER` | The maximum number of documents per input in combine mode (default 10000) |
| `--xsd FILE` | Validate every document against this XML Schema and compare the result with the expectation. May be repeated |
| `--xsd-version VERSION` | `1.0` (default) or `1.1` |
| `--sch FILE` | Validate every created document against this Schematron and compare the fired rules with the declared expectations (repeatable) |
| `--sch-converter CONVERTER` | How `--sch` files are converted to XSLT: `schxslt2` (default) or `iso` (ISO skeleton) |
| `--sch-xslt FILE` | Like `--sch`, with a Schematron already converted to XSLT (repeatable) |
| `--threads N` | The number of threads that serialise, write and validate the created documents (default 4); `1` processes them one after another. The output and the report are the same for any number |
| `--no-report` | (`generate` only) Do not write the report |
| `--report-dir DIR` | (`check` only) Write the report of the run to this directory (created if needed) |
| `--report-format FORMAT` | The format of the report: `json` (default, `xmlperm-report.json`), `xml` (`xmlperm-report.xml`) or `both` |
| `-q`, `--quiet` | Only print warnings and errors |
| `-v`, `--verbose` | Also print debug messages (e.g. every met expectation), the info messages of the libraries and stack traces |

`coverage` takes `--xsd` (required), `--xsd-version`, `--sch`, `--sch-converter`, `-o` (the output file), `-q` and `-v`;
there the schema and the Schematron are the source of the declarations, not a validation. `--sch-xslt` cannot be
used, because the rules are analysed.

Exit codes: `0` success, `1` an input has errors in its declarations or a document does not meet its
XML Schema expectation, `2` invalid command line, `3` technical error (I/O, unusable XML Schema).
A schema validation error is reported with its line and column in the generated document.

### Docker

The command line client is also available as Docker image [`phelger/xmlperm`](https://hub.docker.com/r/phelger/xmlperm)
(Java 25 JRE, linux/amd64 and linux/arm64), tagged with the version, `latest` (the newest release) and `snapshot`
(the current development version). The arguments of `docker run` after the image name are passed to the client.
The working directory in the container is `/data`. The recommended way: run it from the directory with your files,
mount that directory with `-v "$PWD:/data"`, and use paths relative to it:

```
docker run --rm -v "$PWD:/data" phelger/xmlperm check --xsd invoice.xsd --sch rules.sch invoice.xml
```

Files outside the mounted directory are not visible in the container - an absolute path of the host, or `../`
out of the mounted directory, does not work; mount a common parent directory instead. Files referenced by
declarations (e.g. code lists) must be inside it too. The exit code of the client is the exit code of the
container. On Linux add `--user "$(id -u):$(id -g)"`, so that the files written to `/data` (documents, reports)
belong to you and not to root.

`docker/build-all.sh [version]` (run from `docker/`) builds the image `phelger/xmlperm` of a released version from
`ph-xmlperm-cli/Dockerfile` for linux/amd64 and linux/arm64 and pushes it, tagged `<version>` and `latest`; without the
parameter, the version set in the script is used. The `Dockerfile` (build argument `VERSION`, required) always downloads
`ph-xmlperm-cli-<version>-shaded.jar` from the GitHub release of the tag `ph-xmlperm-parent-pom-<version>`. A local build
is never used, so that no local files end up in the image. Pushing needs a `docker login` first. The image contains an AOT cache of JDK 25 (classes loaded and linked ahead of time), created when the image is built
by a training run (a check of `examples/basic1` of the release) - every run starts considerably faster.

### Report

`generate` writes the report of the run into the output directory: `xmlperm-report.json`,
`xmlperm-report.xml` or both (`--report-format`). It records the effective settings and what was
created, so that test harnesses can pick the documents and their expectations without parsing the
declarations again, and so that a run can be reviewed and reproduced afterwards. It contains no
timestamp, so repeated runs with the same seed create the same report. Excerpt of the JSON form of
a run over the test file `ph-xmlperm-cli/src/test/resources/external/simple.xml` with
`--xsd simple.xsd`:

```json
{
  "xmlperm": "1.0.0",
  "settings": { "combine": false, "xsd": [ "simple.xsd" ], "xsdVersion": "1.0",
                "mutators": [ { "name": "alternative" }, ..., { "name": "identity", "aliases": [ "noop" ] }, ... ] },
  "inputs": [ {
    "file": "simple.xml",
    "baseName": "simple",
    "seed": 0,
    "seedSource": "default",
    "declarations": [ ..., {
      "index": 2, "line": 5, "pi": "xmute", "mutator": "values", "schemaExpectation": "invalid",
      "parameters": [ { "key": "mutator", "value": "values" }, { "key": "values", "value": "XXX" },
                      { "key": "attribute", "value": "currencyID" }, { "key": "schema-invalid" } ],
      "targets": [ { "node": "attribute 'currencyID' of element 'Amount'", "variants": 1 } ],
      "variants": 1
    }, ... ],
    "baseDocument": { "xsd": { "expected": "valid", "verdict": "valid", "expectationMet": true } },
    "documents": [ ..., {
      "file": "simple-2-1.xml",
      "mutations": [ { "declaration": 2, "variant": 1, "name": "value 'XXX'" } ],
      "schemaExpectation": "invalid", "schemaExpectationSource": "declared",
      "xsd": { "expected": "invalid", "verdict": "invalid", "expectationMet": true,
               "errors": [ { "line": 4, "column": 28, "code": "cvc-enumeration-valid",
                             "message": "value \"XXX\" is not in the enumeration", "path": "/Doc[1]/Amount[1]" } ] }
    }, ... ]
  } ],
  "summary": { "inputs": 1, "failedInputs": 0, "documents": 5, "expectationsNotMet": 1 }
}
```

* `settings` - the effective options of the run: `combine`, `maxCombinations` (combine mode only),
  `seed` (only if `--seed` was given), `xsd` and `xsdVersion` (only with `--xsd`), and the
  registered `mutators` with their aliases, and the `resourceDirectories` (only if given).
* `file` - the input path as given on the command line; `baseName` the prefix of its documents.
* `seed` - the seed used for the input (see "Generated documents") and `seedSource` where it comes
  from (`parameter`, `document` or `default`); `notation` - the target selected by the document
  declaration, if any; `xpathVersion` - the XPath version of the `xpath` expressions.
* `declarations` - every declaration of the input with its 1-based index (the number in the file
  names), the line of the processing instruction, all key/value pairs as written (flags have no
  `value`), the resolved targets and the number of variants. `id` and `description` are copied
  to the top level if present.
* `messages` - the warnings and errors of the analysis (`level`, `line` if known, `text`), if any.
  An input with errors has no `documents`.
* `baseDocument` - only with `--xsd` or `--sch`: the validations of the input without mutations.
* `schematron` (in documents and `baseDocument`) - only with `--sch`/`--sch-xslt`: the rule IDs that
  must fire (`toFire`) and must not fire (`notToFire`), `unchanged` for `schematron-unchanged` (then `toFire`
  are the rules of the document without mutations and no other rule may fire), whether the expectation is met, an `error` if
  the validation failed, and every fired rule (`id`, `report` for successful reports, `flag`,
  `location`, `test`, `text`). The `settings` contain the Schematron `files` and the `converter`.
* `documents` - every created document with its file name (relative to the output directory),
  the applied mutation(s) (several in combine mode; `knownInvalid` marks a variant the mutator
  knows to be invalid, `recomputed` lists the recomputed values as `xpath = 'value'`), the expectation with its source (`declared` or `derived`, only if there is
  an expectation) and, with `--xsd`, the validation result. `verdict` is `valid`, `invalid` or `no-verdict`; `line` and `column` of an
  error refer to the generated document.

* `summary` - the number of inputs, of inputs with errors, of created documents and of documents
  that do not meet their XML Schema expectation.

Fields without a value are omitted, `false` flags too. The XML form has the same structure in the
namespace `urn:fdc:helger.com:2026:xmlperm:report:1`: scalar values are attributes, lists are
repeated child elements (`input`, `declaration`, `parameter`, `target`, `document`, `mutation`,
`error`, `mutator`, `alias`, `xsd` for a schema file), and the texts of messages and validation
errors are element content. It is described by the XML Schema `schemas/xmlperm-report-1.xsd` in
`ph-xmlperm-report`:

```xml
<report xmlns="urn:fdc:helger.com:2026:xmlperm:report:1" xmlperm="1.0.0">
  <settings combine="false" xsdVersion="1.0">
    <xsd>simple.xsd</xsd>
    <mutator name="alternative" />
    ...
  </settings>
  <input file="simple.xml" baseName="simple" seed="0" seedSource="default">
    <declaration index="2" line="5" pi="xmute" mutator="values" schemaExpectation="invalid" variants="1">
      <parameter key="mutator" value="values" />
      ...
    </declaration>
    ...
    <document file="simple-2-1.xml" schemaExpectation="invalid" schemaExpectationSource="declared">
      <mutation declaration="2" variant="1" name="value 'XXX'" />
      <xsd expected="invalid" verdict="invalid" expectationMet="true">
        <error line="4" column="28" code="cvc-enumeration-valid" path="/Doc[1]/Amount[1]">value "XXX" is not in the enumeration</error>
      </xsd>
    </document>
  </input>
  <summary inputs="1" failedInputs="0" documents="5" expectationsNotMet="1" />
</report>
```

## Maven Usage

Add the following to your `pom.xml`, replacing `x.y.z` with the latest version:

```xml
<dependency>
  <groupId>com.helger.xmlperm</groupId>
  <artifactId>ph-xmlperm-core</artifactId>
  <version>x.y.z</version>
</dependency>
```

Alternate usage as a Maven BOM (put it in the `<dependencyManagement>` section and omit the versions of the XMLPerm dependencies):

```xml
<dependency>
  <groupId>com.helger.xmlperm</groupId>
  <artifactId>ph-xmlperm-bom</artifactId>
  <version>x.y.z</version>
  <type>pom</type>
  <scope>import</scope>
</dependency>
```

## Building from Source

Prerequisites:
- Java 21+
- Apache Maven 3.9+

```bash
mvn clean install
```

## News and Noteworthy

See the [News and noteworthy](https://github.com/phax/xmlperm/wiki/News-and-noteworthy) page of the wiki.

---

My personal [Coding Styleguide](https://github.com/phax/meta/blob/master/CodingStyleguide.md) |
It is appreciated if you star the GitHub project if you like it.
