# XMLPerm

XMLPerm - **XML** **Perm**utations

A Java library to create mutated variants of XML documents for testing XML Schemas, Schematron
rules and XML processing software. The mutations are declared directly in the XML document with
processing instructions, in a notation compatible with [xml-mutate](https://github.com/itplr-kosit/xml-mutate).

Mutations can be applied to elements, attributes, text nodes, CDATA sections and comments.

## Example

```xml
<?xml version="1.0" encoding="UTF-8"?>
<Invoice xmlns:cbc="urn:cbc">
  <?xmute mutator="values" values="EUR, USD, XXX" attribute="currencyID" description="Currencies"?>
  <cbc:Amount currencyID="EUR">100.00</cbc:Amount>
  <?xmute mutator="remove" schema-invalid?>
  <cbc:Note>Hello</cbc:Note>
</Invoice>
```

This creates four documents: three with a different `currencyID` and one without the `cbc:Note`.
Each generated document contains exactly one mutation and none of the declarations.

## Modules

* **`ph-xmlperm-bom`** - the Bill of Materials (BOM) that contains the versions of all XMLPerm artifacts for use in `<dependencyManagement>`.
* **`ph-xmlperm-api`** - the mutation model and the mutator SPI (`IMutatorSPI`, `IMutationTarget`, `IMutationVariant`, `IMutationContext`, `MutationParameters`).
* **`ph-xmlperm-core`** - the declaration parser, the target resolution, all built-in mutators and the engine (`XMLPermEngine`).

A command line client is planned.

## Declaration notation

A mutation declaration is a processing instruction with the target `xmute` (compatible with
xml-mutate) or `xmlperm` (same syntax). Its data is a list of `key="value"` pairs and bare flag keys:

```xml
<?xmute mutator="empty" description="Empty name" schema-valid schematron-invalid="BR-DE-5"?>
```

* Keys are case insensitive; some keys may be repeated (e.g. `attribute="a" attribute="b"`).
* Values are enclosed in double or single quotes. There are no escape sequences - a value containing
  a double quote uses single quotes. Characters like `<` and `&` are written literally.
* Whitespace around `=` is allowed.

Common keys, valid for every mutator:

| Key | Description |
|-----|-------------|
| `mutator` | Required. The name of the mutator (case insensitive) |
| `id` | Optional user defined ID |
| `description` | Optional description |
| `tags` | Optional tags |
| `xpath` | XPath 1.0 expression selecting the targets (see below) |
| `node` | Kind of the next sibling to select: `element` (default), `text`, `cdata` or `comment` |
| `attribute` | Attribute name(s) on the selected element(s). May be repeated |
| `schema-valid`, `schema-invalid` | Expectation flags (parsed, not yet evaluated) |
| `schematron-valid`, `schematron-invalid` | Expected Schematron rule IDs (parsed, not yet evaluated) |

### Target selection

* Without `xpath`, the target is the first following sibling of the declaration of the kind given
  by `node`: by default the next element; with `node="text"` the next text node that is not only
  whitespace; with `node="cdata"` the next CDATA section; with `node="comment"` the next comment.
* With `xpath`, the expression is evaluated with the parent of the declaration as context node (the
  document for a declaration outside the root element). The variable `$pi` refers to the
  declaration itself, e.g. `xpath="$pi/following-sibling::*[2]"`. Prefixes are resolved with the
  namespace declarations in scope at the declaration (XPath 1.0 has no default namespace). Each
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

Random values (mutators `length` and `reorder`) are created with a seeded random generator, so
repeated runs create the same documents.

## Mutators

"Character content" is the text content of an element without child elements, the value of an
attribute, or the data of a text node, CDATA section or comment.

| Mutator (aliases) | Targets | Parameters | Variants |
|-------------------|---------|------------|----------|
| `identity` (`noop`) | all | - | The unchanged document |
| `remove` | all | - | The target is removed (with the whitespace before it). Not for the root element |
| `empty` | all | `remove-attributes` | All children of an element are removed (optionally its attributes too); other targets get empty content |
| `values` (`code`, `text`) | character content | `values` (required), `separator` (default `,`), `trim` (default `true`) | One per value |
| `whitespace` | character content | `position` (`prefix`, `suffix`, `replace`, `mix` = all, default), `list` (`space`, `tab`, `newline`; default all), `length` (default 5) | One per position |
| `length` | character content | `lengths`, `min-length`, `max-length`, `charset` (`alpha`, `alnum` default, `numeric`) | Random text of each length, plus min-1, min, max, max+1 |
| `case` | character content | `mode` (`upper`, `lower`; default both) | One per mode |
| `chars` | character content | `set` (`amp`, `lt`, `gt`, `quot`, `apos`, `nbsp`, `zwsp`, `bom`, `rtl`, `combining`, `latin1`, `cjk`, `emoji`; default all), `position` (`prefix`, `suffix` default, `replace`) | One per set and position |
| `to-cdata` | element, text | - | The text becomes a CDATA section |
| `to-text` | element, CDATA | - | CDATA sections become text nodes |
| `split-cdata` | element, CDATA | `at` (default: middle) | One CDATA section split into two, one per position |
| `duplicate` | element, comment | `count` (default 1) | Copies inserted after the target, one per count |
| `move` | element | `position` (`first`, `last`, `before-previous`, `after-next`; default all applicable) | The element moved among its sibling elements |
| `reorder` | element | `mode` (`all` default, `reverse`, `random`), `max` (default 100), `count` (default 10) | Permutations of the child elements, never the original order |
| `rename` | element, attribute | `name`, `namespace`, `no-namespace` | One per name, per namespace, and one without namespace |
| `insert` (`add`) | all | `xml`, `position` (`before`, `after` default, `first-child`, `last-child`), `value` | One per fragment and position; for a missing attribute one per value |
| `replace` | element, text, CDATA, comment | `xml` (required) | The target replaced by each fragment |
| `wrap` | element | `name` (required) | The element wrapped in a new element, one per name |
| `unwrap` | element | - | The element replaced by its content. Not for the root element |
| `alternative` | element | - | The element replaced by the XML fragment in each of its child comments |

Notes:

* `move` and `reorder` move an element together with its unit: the whitespace, comments and
  processing instructions directly before it. `reorder` requires an element without text content.
* `duplicate`, `insert` (`before`/`after`) copy the whitespace before the target, so that the
  indentation is kept.
* Qualified names in `name` (for `rename` and `wrap`) are resolved like in XML: a prefix must be
  bound at the declaration, an unprefixed element name is in the default namespace in scope, an
  unprefixed attribute name has no namespace.
* XML fragments (`xml`, `alternative` comments) may use all namespace prefixes in scope at the
  declaration.

## Serialisation

Documents are parsed once into a DOM and written with the JDK built-in identity transformer. The
output is UTF-8 with the declaration `<?xml version="1.0" encoding="UTF-8"?>`, and every top-level
node on its own line. Everything inside the root element - including indentation - is kept, except
what the DOM does not preserve: attribute quotes become double quotes, attributes may be reordered,
empty elements are written as `<x/>`, character and entity references are written as characters
(escaped where needed), and an empty CDATA section is not written. A `DOCTYPE` is not allowed in the
input.

## Usage

```java
final XMLPermEngine aEngine = new XMLPermEngine (new XMLPermSettings ().setSeed (42));
final XMLPermAnalysis aAnalysis = aEngine.analyze (Path.of ("invoice.xml"));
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

Custom mutators implement `IMutatorSPI` and are registered via
`META-INF/services/com.helger.xmlperm.api.IMutatorSPI`.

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

v1.0.0 - work in progress
* Initial version
* Mutation declarations as `xmute` (xml-mutate compatible) and `xmlperm` processing instructions
* Target selection via next sibling, `node`, `xpath` (with `$pi`) and `attribute`
* 20 built-in mutators for elements, attributes, text, CDATA and comments
* Single mode (one mutation per document) and combine mode (cartesian product with limit)
* Reproducible random values via a seed

---

My personal [Coding Styleguide](https://github.com/phax/meta/blob/master/CodingStyleguide.md) |
It is appreciated if you star the GitHub project if you like it.
