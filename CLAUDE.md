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

**Dependency flow:** `ph-xmlperm-api` <- `ph-xmlperm-core`. A picocli CLI (`ph-xmlperm-cli`, modelled on
`../ph-scuba`) and a validation module (XSD/Schematron expectations) are planned; the expectation keys
are already parsed but not evaluated.

### ph-xmlperm-bom
BOM of all library modules. Add new library modules here; a CLI module is deliberately not part of it.

### ph-xmlperm-api
Model and SPI: `IMutatorSPI` (ServiceLoader), `IMutationTarget`, `IMutationVariant`, `IMutationContext`,
`MutationParameters` (ordered multimap, lower case keys), `MutatorParam`, `EMutationTargetType`,
`CXMLPermVersion`.

### ph-xmlperm-core
- `XMLPermEngine.analyze` parses the input once (`XMLPermDOMReader`: namespace aware, no coalescing, comments
  kept, DOCTYPE disallowed), finds `xmute`/`xmlperm` PIs in document order, parses them (`DeclarationParser`),
  validates keys against `CXMLPerm` common keys and the mutator's `MutatorParam`s, resolves targets
  (`TargetResolver`) and lets the mutator create the variants. Line numbers come from a second StAX pass
  (StAX reports the PI end; the start line is derived by counting newlines in the PI data).
- After a successful analysis the declaration PIs (plus preceding whitespace-only text) are removed from the
  analysed DOM, and each target's position is stored as a `TargetLocator` (child index path).
- `XMLPermEngine.generate` deep-clones the base DOM per result, resolves the locator in the clone and applies
  the variant. Combine mode resolves all targets before applying any variant. Results stream to an
  `IThrowingConsumer`.
- **Variant contract:** variants are created from the original DOM but applied to a clone, so they must never
  hold references to original nodes - only precomputed values (strings, indices, parsed fragments from a
  separate document).
- `XMLPermSerializer` uses the JDK identity transformer (`TransformerFactory.newDefaultInstance`, one per
  thread), writes its own XML declaration and each top-level node on its own line. ph-commons `XMLWriter` was
  rejected because it reorders namespace declarations and writes `<x />`.
- Mutators live in `com.helger.xmlperm.core.mutator` and are registered in
  `META-INF/services/com.helger.xmlperm.api.IMutatorSPI`. Character content mutators extend
  `AbstractCharacterDataMutator` and only compute new strings. "Unit" of an element (moved by `move`/`reorder`)
  = the element plus directly preceding whitespace-only text, comments and PIs (`XMLPermDOMHelper.getUnit`).

### Tests
Mutator tests use inline documents and exact expected output via `XMLPermTestHelper.assertResults` (XML
declaration and final newline stripped). Expectations are derived from the rules, not snapshotted.

## Documentation

The README is the user documentation (notation, mutator table, News and noteworthy). Keep the mutator table in
sync with the code when adding or changing mutators or parameters.
