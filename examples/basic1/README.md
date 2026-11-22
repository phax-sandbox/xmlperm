# Basic example: Schematron rule development

The files of the wiki page [Schematron Rule Development](https://github.com/phax/xmlperm/wiki/Schematron-Rule-Development),
to play with: an order with nine Schematron rules, each showing a typical situation. Only the CLI JAR is needed -
build it with `mvn install` in the project root, or set `CLI_JAR`.

| File | Content |
|------|---------|
| `order.xsd` | The XML Schema of the order (namespace `urn:example:order`) |
| `order.xml` | The sample instance: valid against the schema, no rule fires |
| `order.sch` | The rules ORD-01 to ORD-09 |
| `order-covered.xml` | The output of step 2: the sample with the declarations of the schema coverage and the Schematron claims |
| `order-hand.xml` | The hand written tests of step 3 (ORD-06) |
| `order-changed.sch` | `order.sch` with ORD-08 changed by mistake from `> 0` to `>= 0`, for step 4 |
| `common.sh` | The settings shared by the scripts |

| Script | Step |
|--------|------|
| `step1-check-sample.sh` | 1 - check that the sample is valid and fires no rule |
| `step2-coverage.sh` | 2 - write `order-covered.xml`, list the coverage of every rule, check the result |
| `step3-check-hand.sh` | 3 - check the hand written tests |
| `step4-check-all.sh [SCHEMATRON]` | 4 - check all tests against `order.sch`, or against another Schematron: `step4-check-all.sh order-changed.sch` shows the failing test (exit code 1) |
| `step4-generate.sh` | 4 - create all documents and the JSON report in `target/` (not under version control) |

What the rules show, and what `step2-coverage.sh` reports for them:

| Rule | Situation | Coverage |
|------|-----------|----------|
| ORD-01 | An element must exist | covered - claim on the variant of the schema coverage that removes `Buyer` |
| ORD-02 | A code list | covered - the other code must not fire, changed codes and the empty value must fire |
| ORD-03 | A sum | covered - an amount changed as it is (fires) and with the total recomputed (must not fire) |
| ORD-04 | Forbids an element the schema does not declare | unsupported - the rule can never fire for a valid order |
| ORD-05 | Forbids an optional element | covered - the element is built from the schema and inserted |
| ORD-06 | A compound test | unsupported - tested by hand in `order-hand.xml` |
| ORD-07 | A rule after another rule with the same context in the same pattern | not reachable - Schematron applies only the first matching rule of a pattern, so it never fires |
| ORD-08 | A comparison | covered - the quantity `1` must not fire, `0` must fire |
| ORD-09 | Repeats a constraint of the schema | schema invalid - an empty amount is never valid against the schema |

Ideas to play with: fix ORD-04 (add `Discount` to the schema) and ORD-07 (move it into its own pattern) and run
step 2 again; change a rule and see which test fails in step 4; add a sample with a buyer e-mail.
