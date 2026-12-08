# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Test Commands

```bash
mvn clean install                  # Full build with tests
mvn test -pl ph-xmlperm-core       # Tests of a single module
mvn test -pl ph-xmlperm-core -Dtest=StructureMutatorsTest
```

Java 21+ and Maven 3.9+ required (`java.version` 21 in the parent POM). Formatting, licence headers and
forbiddenapis are enforced by the parent POM (`com.helger:parent-pom`).

## Naming

The project is "XMLPerm" (XML permutations). GitHub repository `phax/xmlperm`, Maven groupId
`com.helger.xmlperm`, artifacts `ph-xmlperm-*`, package root `com.helger.xmlperm`.

## Architecture

**Dependency flow:** `ph-xmlperm-api` <- `ph-xmlperm-core` <- `ph-xmlperm-xsd`, `ph-xmlperm-report`,
`ph-xmlperm-genericode` and `ph-xmlperm-schematron` (each on core only), `ph-xmlperm-coverage` (on xsd),
`ph-xmlperm-schematron-coverage` (on coverage and schematron) <- `ph-xmlperm-cli`. Schematron expectations
(`schematron-valid`/`-invalid`, rule IDs separated by whitespace; `MutationDeclaration.getSchematron*RuleIDs`,
combined per document in `MutationResult.getSchematronRuleIDsToFire`/`NotToFire`; the flag `schematron-unchanged`
(`isSchematronUnchanged`, not combinable with the lists, per document only if all mutations have it) compares with the
fired rules of the base document - `XmlPermSchematronValidator.check (result, bytes, baseCheck)`, rules keyed by
`SchematronFiredRule.getKey`) are evaluated by
`ph-xmlperm-schematron`; a Schematron error never meets the expectation (`SchematronCheckResult.isExpectationMet`),
and the CLI checks the Schematron only for documents whose XSD verdict is not invalid (the Schematron expects
schema-valid input). The common key `variants` (repeatable, one exact variant name per key) selects variants of a
declaration (`XmlPermEngine._selectVariants`); the Schematron coverage splits declarations with it.

### ph-xmlperm-bom
BOM of all library modules. Add new library modules here; a CLI module is deliberately not part of it.

### ph-xmlperm-api
Model and SPI: `IMutatorSpi` (ServiceLoader), `IMutationTarget`, `IMutationVariant`, `IMutationContext`,
`MutationParameters` (ordered multimap, lower case keys), `MutatorParam`, `EMutationTargetType`,
`CXmlPermVersion`.

### ph-xmlperm-core
- `XmlPermEngine.analyze` parses the input once (`XmlPermDomReader`: namespace aware, no coalescing, comments
  kept, DOCTYPE disallowed), finds `xmute`/`xmlperm` PIs in document order (an optional document declaration
  before the root, a PI with only the keys `notation`/`seed`/`xpath-version`/`generated-from` (the last is
  information only): `notation` selects one target and the other target's PIs stay in the output, without it mixing both targets is an error; `seed` is used unless
  `XmlPermSettings.isSeedExplicit` - the CLI `--seed` has no default for that reason; the effective seed is
  `XmlPermAnalysis.getSeed`), parses them (`DeclarationParser`),
  validates keys against `CXmlPerm` common keys and the mutator's `MutatorParam`s, resolves targets
  (`TargetResolver`: XPath 1.0 with the JDK, other versions via the api `IXPathEvaluator` registered in
  `XmlPermSettings.setXPath31Evaluator` - the document declaration key `xpath-version` selects 3.1, without an evaluator
  that is an error; the per-document evaluator is created lazily once per analysis) and lets the mutator create the
  variants. Line numbers come from a second StAX pass
  (StAX reports the PI end; the start line is derived by counting newlines in the PI data).
- After a successful analysis the declaration PIs (plus preceding whitespace-only text) are removed from the
  analysed DOM, and each target's position is stored as a `TargetLocator` (child index path).
- `recompute-xpath`/`recompute-value` (common keys, always an adjacent pair - `_validateRecomputePairs` checks the key order, not just the counts; pairs repeatable; `XmlPermRecompute`): after the
  variant is applied, the value (string of one item) is written to the selected elements/attributes, pair by pair,
  context = the declaration's parent (child index path resolved in the copy before the variant), no `$pi`. XPath 3.1
  re-creates the XDM snapshot per pair (`IXPathDocumentEvaluator.evaluateString`, declaration nullable). The analysis
  dry-runs every variant so errors are declaration errors; combine mode recomputes after all variants and throws on
  error. The variant name is unchanged; `AppliedMutation.recomputed` and the report field `recomputed` list the values.
- `XmlPermEngine.generate` deep-clones the base DOM per result, resolves the locator in the clone and applies
  the variant. Combine mode resolves all targets before applying any variant. Results stream to an
  `IThrowingConsumer`.
- **Variant contract:** variants are created from the original DOM but applied to a clone, so they must never
  hold references to original nodes - only precomputed values (strings, indices, parsed fragments from a
  separate document).
- `XmlPermDomReader` parses with `XmlPermDocumentBuilderCache` (one `DocumentBuilder` per thread, factory configured
  like ph-commons `DOMReader`, which creates a new factory and builder per document for non-default settings - about
  5% of a `check` run); `XmlPermSchematronValidator` uses it too and parses each document once for all Schematrons.
- `XmlPermSerializer` writes with the own `XmlPermDomWriter` (DOM straight to UTF-8 bytes): about twice as fast as
  the JDK identity transformer it replaced (2026-11-20, ~70-100 us vs ~160 us per 220 KB e-invoice) and byte-identical
  to it - escaping, C1/non-BMP character references, namespace order (document element's namespace first), empty
  CDATA omitted - except where the JDK output is wrong (a prefix rebound although an attribute of the element still
  uses it; the writer then uses a new `ns<n>` prefix). It was checked with a differential fuzz test against the JDK
  (35,000 mutated documents, outputs re-parsed and compared namespace-aware). Hot path: `_writeEscaped` encodes the
  string once and copies runs of bytes found via a `boolean[256]` safe table - keep it that way. ph-commons
  `XMLWriter` is not used: it reorders namespace declarations, writes `<x />` and was 7x slower (still about 2x after
  the `StringReplace`/`XMLCharHelper`/`XMLMaskHelper` fixes in ph-commons 12.7.2: ~170-200 us per 220 KB e-invoice).
- Writer hints per node (mutators `attribute-order`, `char-ref`): `XmlPermAttributeOrder` (element user data) and
  `XmlPermCharRefs` (text/attribute user data) mark the document too; the writer only looks for node hints when the
  document is marked, so the common path stays fast.
- Document level serialisation (mutators `encoding`, `doctype`, `xml-declaration`): an `XmlPermXmlDeclaration` (built
  last, naming the declared encoding), an `XmlPermDoctype` (written after the XML
  declaration; an entity reference replaces the private-use `XmlPermDoctype.PLACEHOLDER` text) and/or an
  `XmlPermEncoding` are attached to the document copy as DOM user
  data; `XmlPermSerializer.getAsBytes` then writes UTF-8 with the fast writer and re-encodes (declaration replaced,
  unencodable characters as character references - the mutator guarantees they only occur in text and attribute
  values, BOM). `XmlPermSerializer.getAsString (Document)` always returns the UTF-8 content; decode written bytes with
  `getAsString (byte[], Document)` (the CLI validates that).
- Mutators live in `com.helger.xmlperm.core.mutator` and are registered in
  `META-INF/services/com.helger.xmlperm.api.IMutatorSpi`. Character content mutators extend
  `AbstractCharacterDataMutator` and only compute new strings. "Unit" of an element (moved by `move`/`reorder`)
  = the element plus directly preceding whitespace-only text, comments and PIs (`XmlPermDomHelper.getUnit`).

### ph-xmlperm-xsd
`XmlPermXsdValidator` validates generated documents with the native validator of phoxtrot (`phoxtrot-xsd`,
`../phoxtrot`; `XsdSchema.compileFiles` + `validateText`, thread-safe, schema compiled once; `EXsdVersion` is in
`phoxtrot-xpath`) and compares the verdict (`EXsdVerdict`: valid, invalid, no-verdict for
`XsdUnsupportedException`) with the expectation (`EExpectedValidity` in core:
`MutationDeclaration.getSchemaExpectation` from the flags; per variant `AppliedMutation.getSchemaExpectation`: the
declared one, else "invalid" if `IMutationVariant.isKnownInvalid` - mutators only ever derive "invalid", never
"valid", and only for constraints the declaration states or the schema type defines (`number`: `invalid` mode only with
a stated `type` or schema type, not the default `decimal`); `MutationResult.getSchemaExpectation` combines the mutations:
any invalid -> invalid, all valid -> valid, else unspecified; `isSchemaExpectationDerived` for the report). Validation works on the serialised text, so it judges
exactly the written bytes; error lines refer to the generated document.
`XmlPermXPath31Evaluator` implements the api `IXPathEvaluator` with phoxtrot (`DomToXdm.convertWithMapping` once per
document plus a reverse identity map; default namespace in scope = default element namespace; the default resource
resolver finds nothing, so `doc ()` cannot read files); the CLI always registers it.
`PatternMutator` (mutator `pattern`, SPI file of this module, so it is only available with ph-xmlperm-xsd) generates
values with the package-private `XsdRegexGenerator` (own XSD regex parser; char classes are predicates plus probe
characters, categories/blocks approximated with the JDK) and verifies every value with phoxtrot `XsdPatternMatcher` -
only verified non-matches are known invalid (and only if whitespace normalisation cannot change them). Schema patterns
come from `SchemaTypeInfo.patterns` (one list per restriction step), which needs the schema compiled with
`XsdCompileOptions.setKeepDocumentation (true)` - `XmlPermXsdValidator.createFromFiles` does that.
`XmlPermXsdInstanceBuilder` builds the smallest valid fragment of an element declaration (XSD 1.0: required attributes
and particles, first buildable choice alternative, values checked with `XsdSimpleTypeView.isValidValue`, substitution
member for abstract elements, `urn:xmlperm:wildcard` element for required lax wildcards) with an optional forced path;
its unsupported features are listed in its Javadoc and on the wiki page Schema-Coverage - keep both in sync.
`XmlPermRepeatableElements` (used by schopti to measure how validation cost grows) finds the element groups of a
document (by name path from the root) whose maxOccurs is unbounded or above a limit (`SchemaElementInfo` of
`XmlPermXsdTypeSource`), and creates a copy with one group repeated by a factor (copies of the same-named siblings,
cyclically, after the last one, capped by maxOccurs); business rules and identity constraints are not maintained.
`XmlPermXsdTypeSource` implements the api `ISchemaTypeSource`: the engine passes the analysed document (serialised,
declarations still in) once per input to `assess`, which calls phoxtrot `XsdSchema.assessText` (governing types per
node, `xsi:type` etc. resolved) and maps each simple type (or simple content) to `SchemaTypeInfo` with
`XsdSimpleTypeView.getEffectiveFacets` (built-in bounds included). Per element it also provides `SchemaElementInfo` (`ISchemaTypeLookup.getElementInfo`, `IMutationContext.getSchemaElementInfo`): minOccurs/maxOccurs from the
particle in the parent's content model (only if all enclosing groups occur once and are no choice with alternatives,
else `null`), nillable/default/fixed of the declaration (phoxtrot `XsdNodeType.declaration`), the `xsi:type` candidates
(`derivedTypes`/`forbiddenTypes` from the base chains of the global types, built once per schema; built-in base types
like `xs:anyType` are not listed) and the attribute uses of
the type. Nodes are keyed by the element-only position path
(`XmlPermDomHelper.getElementPath`), which both parsers agree on. Mutators read it via
`IMutationContext.getSchemaTypeInfo`; without a source it is `null` and mutators use their parameters only - every
mutator must keep working without a schema. The CLI sets the source whenever `--xsd` is given.

### ph-xmlperm-coverage
`XmlPermCoverageGenerator` assesses an instance with `XmlPermXsdTypeSource` (element positions collected before any
insertion) and inserts declarations before each element: `occurrence` (once per same-named sibling group, only if the
occurrence is known), `nil`, `fixed-default`, the value mutators by built-in type / facets (`_getValueMutators`), and
`remove ... schema-invalid` for required attributes. It only adds declarations whose variants are proven by the
mutators themselves - never add explicit `schema-valid` claims. The schema facts are written as mutator parameters (and the type into
`description`), so the covered document works without the schema too; what a parameter cannot state ends the
description with "needs the schema" (`xsi-type`, multi-step patterns, non-string enumerations). The test runs the
covered document with and without the schema and requires identical documents and expectations for all other
declarations - keep that when adding mappings. The CLI names the schema files in `generated-from` of the document
declaration. The test runs the generated document through the engine
and validates every result with phoxtrot; keep that end-to-end check when adding mappings. CLI command `coverage`.

### ph-xmlperm-schematron
`XmlPermSchematronValidator` takes ready `ISchematronResource`s and depends only on `ph-schematron-api` - never add a
converter, processor, `-engine-factory` or `-pure-xpath` (the last two pull Saxon) to this module; the application or the
CLI chooses them. Fired rules = SVRL failed asserts + successful reports (`SVRLHelper`), compared by ID in
`SchematronCheckResult`. The CLI (`CliSchematronOptions`: `--sch`, `--sch-converter schxslt2|iso`, `--sch-xslt`) bundles
`-schxslt2`, `-isosch`, `-xslt` and `-phoxtrot` only - no Saxon in the shaded JAR. ph-schematron 11.2.1-SNAPSHOT (SchXslt2 SVRL
extensions `ruleId`/`patternId` readable since 11.1.0) builds against phoxtrot 0.6.0; keep `phoxtrot.version` aligned with it; the parent manages `phoxtrot-xslt` at `phoxtrot.version` so all phoxtrot modules converge.

### ph-xmlperm-schematron-coverage
`XmlPermSchematronCoverageGenerator` needs an XSD (no duplicate mutations of the XSD coverage, Schematron expects
schema-valid input) and a Schematron-clean input. It runs `XmlPermCoverageGenerator`, reads the Schematrons with
ph-schematron-model (`XmlPermSchematronRules`, `PSPreprocessor` with the own `XPathQueryBindingTransform` - no Saxon),
evaluates rule contexts as `//(context)` with `XmlPermXPath31Evaluator` (first matching rule per pattern), recognises
the test forms in the text (`SchematronTestShape`: exists, not empty, count, code list, decimals, comparison) and
derives candidate declarations at the first context node. Candidates are run in one document; a claim is kept only for
schema-valid documents that the Schematron confirms. Documents byte-identical (SHA-256) to an XSD coverage variant
become claims of that declaration (split with `variants`, ids `coverage-Na`, `-Nb`), the others new `sch-coverage-N`
declarations. Code lists use `values` (not `enumeration`, whose stated codes would claim XSD invalidity). The
result has a status per assertion (`ESchematronCoverageStatus`). Tests: exact expectations on own resources and the
EN 16931 example (`../examples/en16931-ubl`), both run every claim end to end - keep that. Absence rules `not(p)`
(`SchematronTestShape.EKind.ABSENT`, `_addAbsenceCandidates`): the deepest existing element of the path (governing
types from `XsdSchema.assessText` of the base) gets the missing rest built by `XmlPermXsdInstanceBuilder`, inserted
with `insert` in content model order (or the missing attribute). Equations (`SchematronEquation`: `p = expression`, one per
`or` branch with `and` guards, no variables; `_addEquationCandidates`): the branch that holds, the first numeric leaf whose
+1 changes the expression (evaluated on copies), `values` +1 plain (fires) and with `recompute-xpath`/`-value` (absolute
paths, Schematron prefixes rewritten to EQNames where the instance binds them differently; must not fire); the documents get
`xpath-version="3.1"`. Compound tests (`_addCompoundCandidates`, `SchematronTestShape.getBranches`): the `or` branches are
evaluated on the base, if exactly one holds its `and` parts with a known form go through `_addShapeCandidates`; such
claims are guesses (`AssertState.m_bFromCompound`) - none confirmed is "unsupported", not "not confirmed". Backlog: rules
with variables or tolerances.
`XmlPermSchematronMutantGenerator` (same module) does coverage + `XmlPermEngine.generate` in one step for tools that
need failing variants without the declarations (used by schopti): keeps schema-valid documents only (declared invalid
skipped, then `XmlPermXsdValidator`), one per distinct set of rule IDs to fire, failing ones first, then the ones with
changed values; `setMaxMutants` takes each group evenly spread. Mutants are kept as bytes (`XmlPermMutant`), never as
DOMs - thousands per instance are normal. With a maximum only a spread part is kept while generating (at most twice the
maximum per group, thinned by doubling the stride), all are counted: a 1.6 MB instance ran out of 8 GB heap otherwise.

### ph-xmlperm-genericode
`GenericodeCodeListLoader` implements the api `ICodeListLoaderSpi` (ServiceLoader, format `genericode` = key of the
`enumeration` mutator) with ph-genericode (genericode 1.0, `Genericode10CodeListMarshaller`; column by ID, default
the first key column). ph-genericode needs JAXB: `jaxb-impl` is a test dependency here and a runtime dependency of the
CLI only - library users bring their own runtime. Keeps core free of JAXB.

Files referenced by declarations go through `IMutationContext.resolveResource`: relative to the input folder
(`XmlPermEngine.analyze (Path)` passes it; `analyze (byte[], String, Path)`) and the settings' resource folders, the
real path must stay inside one of them - never read files from declarations any other way.

### ph-xmlperm-report
`XmlPermReport` is the model of a run (nested records `Settings`, `Declaration`, `Document`, `XsdCheck`, ...; the
mutable `Input` is filled while documents are created; `Summary` is computed), with own validation records so it does
not depend on `ph-xmlperm-xsd` (the CLI converts `XsdCheckResult`). `XmlPermReportJsonWriter` (ph-json) and
`XmlPermReportXmlWriter` (MicroDOM, namespace `urn:fdc:helger.com:2026:xmlperm:report:1`, schema
`schemas/xmlperm-report-1.xsd`) write the same structure; the test validates the XML against the XSD with phoxtrot.
Field names are documented in the README - keep model, both writers, the XSD and the README in sync. No timestamps, so
reports are reproducible.

### ph-xmlperm-cli
picocli client (`com.helger.xmlperm.cli.XmlPermCli`, shaded JAR), structure copied from `../ph-scuba` (`CliLogOptions`,
`CliLogHandler`, headline via method, `isVerboseRequested` before any logger exists, exception handler -> exit 3).
Commands `generate` and `check` share `AbstractInputCommand` (mixins `CliEngineOptions`, `CliXsdOptions`) and
`InputProcessor` (analyse, generate only if writing or validating, serialise once for writing and validating,
fill the `XmlPermReport.Input`; `--threads` (default 4, `InputProcessor.DEFAULT_THREADS`): the engine generates on the
calling thread, serialising/writing/validating (`_writeAndValidate`, thread-safe) runs on a fixed platform pool with at
most 2 documents per thread in flight, results are logged/counted/reported strictly in creation order (`_drainOne`) so the
output is identical for any thread count - keep that (`CheckCommandTest.testCheckThreads`); virtual threads were measured
and bring nothing (CPU-bound, phoxtrot runs XSLT on its own platform threads); `check` lists every declaration at debug level only, i.e. with `-v` - real documents have
hundreds); `mutators` lists the registry. `generate` writes the report (`--report-format
json|xml|both`, `--no-report`), `check` with `--report-dir` (both via `CliHelper.writeReport`). Exit codes in `XmlPermCli` (0 ok,
1 failure, 2 usage, 3 technical). Tests run in-process via `CliRunner`.
Docker (copied from `../ph-schematron`): `ph-xmlperm-cli/Dockerfile` (Temurin 25 JRE, `WORKDIR /data`, the CVE-2026-114938
JVM flag) downloads the shaded JAR of the build argument `VERSION` (required) from the GitHub release of the tag
`ph-xmlperm-parent-pom-<version>` - never from `target/`, so that no local files end up in the image (`.dockerignore`
excludes the whole context); image `phelger/xmlperm`, built with `docker/build-all.sh [version]` (default is a constant in the script - bump it on release;
released versions only: amd64 + arm64, pushed, `<version>`, `latest`). The asset
`ph-xmlperm-cli-<version>-shaded.jar` must be attached to every GitHub release. The image build has a training run for the JDK 25 AOT cache (`-XX:AOTCacheOutput`, used via `-XX:AOTCache` in the `ENTRYPOINT`; its JVM options must stay identical to those of the `ENTRYPOINT`), with `examples/basic1/order.xsd`, `order.sch` and `order.xml` downloaded from the release tag on GitHub - moving or renaming them breaks the image build. No CI; pushing is done by the user.

### Tests
Mutator tests use inline documents and exact expected output via `XmlPermTestHelper.assertResults` (XML
declaration and final newline stripped). Expectations are derived from the rules, not snapshotted.

## Examples

`examples/` holds use cases, not part of the Maven build. `examples/basic1` holds the files of the wiki page
Schematron-Rule-Development (order example, `step*.sh` per step, `order-covered.xml` is the output of step 2) - keep the
page, the folder and its README in sync. `ExamplesCheckTest` (CLI module) runs `check` with XSD and Schematron on the checked-in example files
(basic1 `order-covered.xml`/`order-hand.xml`, EN `covered/*.xml` and the hand annotated invoice) - regenerate the covered
files when a change breaks it; there is deliberately no separate integration test module. `examples/en16931-ubl` annotates an EN 16931
example invoice and validates the documents with the UBL 2.1 XSD and the EN 16931 Schematron; all inputs (XSDs,
Schematrons, invoices) are copied into the folder; `run.sh` (hand annotated invoice) and `annotate.sh` (schema and
Schematron coverage of `xml/*.xml` into `covered/`, including the bad example `example2-bad.xml`) share `common.sh`,
only need the CLI JAR and both write the documents and the JSON report to the git-ignored `target/<name>` (reports
contain absolute paths, so they are not checked in); `check.sh [FILE...]` runs `check` with both on covered instances
(default `covered/*.xml`) without writing documents; the report goes to the current folder. Its `README.md` documents the derivation of every expectation,
the comparison of the hand and the generated claims, and the findings. Expectations there are derived from the rule tests, like in the
mutator tests.

## Documentation

The user documentation is the wiki in `../xmlperm.wiki` (separate git repository, published as
https://github.com/phax/xmlperm/wiki); "News and noteworthy" lives there (`News-and-noteworthy.md`), not in the README.
The README keeps the compact reference (notation, mutator table) - keep it and the wiki in sync with the code when
adding or changing mutators or parameters, and update `_Sidebar.md` and `Home.md` of the wiki when adding pages.
The mutator pages (`Mutators*.md`) are generated: every example is run through the CLI and the created documents,
derived expectations and phoxtrot verdicts are inserted, so the examples show real output - regenerate them rather
than editing example tables by hand.
