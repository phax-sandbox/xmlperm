# Use case: EN 16931 invoice in UBL 2.1

A real world test of XMLPerm: an official EN 16931 example invoice is annotated with mutation declarations,
each one stating what the UBL 2.1 XML Schema and the EN 16931 Schematron must say about the mutated document.
The command line client creates every document, validates it with both and compares the results with the
expectations.

Status: draft, run on 2026-11-22. Not part of the Maven build. Run all commands from the project root.

## Inputs

Everything needed is in this folder, so the use case runs without other checkouts - only the CLI JAR has to
be built (`mvn install` in the project root, or `CLI_JAR=... run.sh`).

| Folder | Content | Copied from |
|--------|---------|-------------|
| `xml/` | The source invoices for `annotate.sh`: `example1.xml` - `ubl-tc434-example4.xml` (licence EUPL 1.2), reformatted, with the invoice number `xmlperm1` and the currency `EUR`; `example2-bad.xml` - a bad example: `example1.xml` without `cbc:CustomizationID` and with the currency `EURO` | `eInvoicing-EN16931/ubl/examples`, checkout `b17b269` (2026-10-26) |
| `schematron/` | `EN16931-UBL-validation-preprocessed.sch` - the EN 16931 UBL Schematron with abstract patterns and includes resolved (`queryBinding="xslt2"`) | `eInvoicing-EN16931/ubl/schematron/preprocessed`, same checkout |
| `xsd/ubl21/` | `maindoc/UBL-Invoice-2.1.xsd` and all of `common/` | `../ph-ubl/ph-ubl21/src/main/resources/external/schemas/ubl21` |
| `xsd/imported/` | `CCTS_CCT_SchemaModule.xsd`, `xmldsig-core-schema.xsd`, `XAdES01903v132-201601.xsd`, `XAdES01903v141-201601.xsd` | `../ph-xsds` (modules `ph-xsds-ccts-cct-schemamodule`, `-xmldsig`, `-xades132`, `-xades141`) |

Files of the use case itself:

* `ubl-tc434-example4-annotated.xml` - the invoice with 43 declarations (plus the document declaration)
* `run.sh` - runs the hand annotated invoice (step 4): writes its documents and the JSON report
  `xmlperm-report.json` to `target/ubl-tc434-example4-annotated`
* `annotate.sh` - annotates the source invoices automatically (step 5): writes `covered/<name>-covered.xml` for
  every `xml/*.xml`, then runs it - the documents and the JSON report go to `target/<name>-covered`
* `check.sh [FILE...]` - checks covered instances (default: all `covered/*.xml`) against the XSD and the
  Schematron: creates their documents in memory and compares the results with the declarations; writes no
  documents, only the JSON report `xmlperm-report.json` of the run to the current folder; exit code 1 if a document
  does not meet its expectations
* `covered/` - the results of `annotate.sh`
* `target/` - the documents and reports of the runs (not under version control: the reports name the files with
  absolute paths)
* `common.sh` - the settings shared by both scripts (CLI JAR, XSD and Schematron options); `CLI_JAR` can be set
  to use another JAR

The run of 2026-11-22 used `ph-xmlperm-cli-1.0.0-SNAPSHOT-shaded.jar`, built 2026-11-21 after `f961c44`.

Why example 4: small (192 lines) but complete - seller, buyer, delivery, payment means, two VAT rates
(25 % and 12 %), document totals and three lines - so most EN 16931 rule groups apply to it.

## Step 1 - Make the UBL 2.1 schema compile

The UBL 2.1 schemas import four namespaces without `schemaLocation` (ph-ubl resolves them at runtime):

| Imported by | Namespace | XSD |
|-------------|-----------|-----|
| `UBL-UnqualifiedDataTypes-2.1.xsd` | `urn:un:unece:uncefact:data:specification:CoreComponentTypeSchemaModule:2` | `xsd/imported/CCTS_CCT_SchemaModule.xsd` |
| `UBL-SignatureAggregateComponents-2.1.xsd` | `http://www.w3.org/2000/09/xmldsig#` | `xsd/imported/xmldsig-core-schema.xsd` |
| same | `http://uri.etsi.org/01903/v1.3.2#` | `xsd/imported/XAdES01903v132-201601.xsd` |
| same | `http://uri.etsi.org/01903/v1.4.1#` | `xsd/imported/XAdES01903v141-201601.xsd` |

With only the first two, phoxtrot reports `unresolved element ref {http://www.w3.org/2000/09/xmldsig#}Signature`.
Passing all five files as `--xsd` entry documents resolves every import by namespace - no catalogue, no
entity resolver, no change to XMLPerm needed.

## Step 2 - Baseline

The unchanged invoice (with a single `identity` declaration) is valid against the UBL 2.1 XSD and no EN 16931
rule fires - neither fatal nor warning (the Schematron has 284 fatal and 698 warning assertions). This is the
precondition for every expectation below: a rule that fires in a mutated document fires because of the
mutation.

## Step 3 - Annotate

Rules for writing the declarations:

1. Every `schematron-invalid` ID is derived from the `test` of that assertion in the Schematron and the values
   in the invoice, never copied from a run. The test expressions were read from the `.sch` file.
2. `schema-valid`/`schema-invalid` is derived from the cardinalities and types of UBL 2.1 (e.g. `cbc:ID` of the
   invoice and of a line is `1..1`, `cbc:PaymentMeansCode` is `1..1`, `cac:Country`, `cbc:RegistrationName`
   and `cbc:Name` of an item are optional, all codes are `xsd:normalizedString`, amounts are `xsd:decimal`
   with a required `currencyID`).
3. A declaration claims an ID only if it fires for *every* variant of the declaration.
4. Code values used as "outside the code list" were checked against the list in the assertion - `XYZ` turned
   out to be a valid UN/ECE Rec 20 unit code, and `381` is in the list of BR-CL-01, but in the credit note
   part, so it is invalid as invoice type code.

### Declarations

| ID | Mutator | Target | Schema | Must fire | Must not fire | Derived from |
|----|---------|--------|--------|-----------|---------------|--------------|
| `doc-encoding` | `encoding` (5 encodings) | root | valid | - | unchanged | same content in UTF-16, UTF-16LE, UTF-8 with BOM, ISO-8859-1, US-ASCII |
| `doc-xml-declaration` | `xml-declaration` | root | valid | - | unchanged | same content |
| `price-negative` | `values` `-1.00` via `xpath` (3 targets) | `cbc:PriceAmount` of each line | valid | BR-27 | | `(cac:Price/cbc:PriceAmount) >= 0` |
| `spec-id-missing` | `remove` | `cbc:CustomizationID` | valid | BR-01 | | `normalize-space(cbc:CustomizationID) != ''` |
| `invoice-number-missing` | `remove` | `cbc:ID` | invalid | BR-02 | | `1..1` in UBL; `normalize-space(cbc:ID) != ''` |
| `invoice-number-empty` | `empty` | `cbc:ID` | valid | BR-02 | | empty `normalizedString` is valid |
| `invoice-number-namespace` | `namespace` | `cbc:ID` | (derived) | - | | variants differ: prefix changes keep everything, the counterpart namespace removes `cbc:ID` |
| `issue-date-invalid` | `datetime` `mode="invalid"` | `cbc:IssueDate` | invalid (derived) | - | | no EN 16931 rule checks the lexical form |
| `type-code-valid` | `values` `326, 384, 389` | `cbc:InvoiceTypeCode` | valid | | BR-CL-01 | invoice part of the UNTDID 1001 list |
| `type-code-invalid` | `values` `381, 999` | `cbc:InvoiceTypeCode` | valid | BR-CL-01 | | not in the invoice part of the list |
| `note-subject` | `values` `#AAI#...`, `#QQQ#...` | `cbc:Note` | - | - | | mixed on purpose (no claim) |
| `note-split` | `split-text` | `cbc:Note` | valid | | unchanged | same string value |
| `currency-other` | `values` `EUR` | `cbc:DocumentCurrencyCode` | valid | BR-CO-15 | BR-CL-04 | no `TaxAmount[@currencyID='EUR']` |
| `currency-unknown` | `values` `DKX, dkk` | `cbc:DocumentCurrencyCode` | valid | BR-CL-04 BR-CO-15 | | not in ISO 4217; no amount in that currency |
| `seller-scheme-unknown` | `values` `GLN` on `@schemeID` | seller `cbc:ID` | valid | BR-CL-10 | | not in the ISO 6523 ICD list |
| `seller-country-missing` | `remove` | seller `cac:Country` | valid | BR-09 | | `normalize-space(cac:Country/cbc:IdentificationCode) != ''` |
| `seller-country-invalid` | `values` `XX, dk` | seller country code | valid | BR-CL-14 | | not in ISO 3166-1 |
| `seller-vat-prefix` | `values` `16356706, XX16356706` | seller VAT `cbc:CompanyID` | valid | BR-CO-09 | | first two characters not a country code |
| `seller-name-missing` | `remove` | seller `cbc:RegistrationName` | valid | BR-06 | | |
| `seller-name-charref` | `char-ref` | seller `cbc:RegistrationName` | valid | | unchanged | same content |
| `buyer-country-missing` | `remove` | buyer `cac:Country` | valid | BR-11 | | |
| `buyer-name-missing` | `remove` | buyer `cbc:RegistrationName` | valid | BR-07 | | |
| `delivery-country-missing` | `remove` | delivery `cac:Country` | valid | BR-57 | | `exists(cac:Country/cbc:IdentificationCode)` |
| `payment-means-invalid` | `values` `9999, 30 30` | `cbc:PaymentMeansCode` | valid | BR-CL-16 | | not in UNTDID 4461; contains a space |
| `payment-means-missing` | `remove` | `cbc:PaymentMeansCode` | invalid | BR-49 | | `1..1` in UBL |
| `vat-total-wrong` | `number` `mode="relative"` | `cac:TaxTotal/cbc:TaxAmount` | valid | BR-CO-14 BR-CO-15 | | +1, -1, x10, negated, 0 all break both sums |
| `vat-total-currency` | `values` `EUR` on `@currencyID` | `cac:TaxTotal/cbc:TaxAmount` | valid | BR-CO-15 | BR-CL-03 | `count(TaxAmount[@currencyID=$Currency]) eq 1` |
| `vat-subtotal-wrong` | `number` `mode="relative"` | first `cac:TaxSubtotal/cbc:TaxAmount` | valid | BR-CO-14 | | see "Per variant expectations" |
| `vat-rate-no-lines` | `values` `24` | first subtotal `cbc:Percent` | valid | BR-S-08 BR-S-09 BR-CO-17 | | no line with 24 %; 1500 x 24 % = 360 != 375 |
| `line-total-wrong` | `number` `mode="relative"` | `LegalMonetaryTotal/cbc:LineExtensionAmount` | valid | BR-CO-10 BR-CO-13 | | sum of lines and `TaxExclusiveAmount` stay 4000 |
| `total-decimals` | `values` `4675.001` | `cbc:TaxInclusiveAmount` | valid | BR-DEC-14 UBL-DT-01 BR-CO-15 BR-CO-16 | | three decimals; no longer equal to 4000 + 675 and to the payable amount |
| `total-lexical` | `number` `mode="lexical"` | `cbc:TaxInclusiveAmount` | valid | | BR-CO-15 BR-CO-16 | same value - but see "Lexical traps" |
| `payable-wrong` | `number` `mode="relative"` | `cbc:PayableAmount` | valid | BR-CO-16 | | |
| `line-duplicate` | `duplicate` | first `cac:InvoiceLine` | valid | BR-CO-10 BR-S-08 | | lines sum 5000; 25 % lines sum 2500 != 1500 |
| `line-remove` | `remove` | first `cac:InvoiceLine` | valid | BR-CO-10 BR-S-08 | | lines sum 3000; 25 % lines sum 500 |
| `line-id-missing` | `remove` | line `cbc:ID` | invalid | BR-21 | | `1..1` in UBL |
| `unit-code-invalid` | `values` `EACH, ea` on `@unitCode` | `cbc:InvoicedQuantity` | valid | BR-CL-23 | | not in UN/ECE Rec 20/21 |
| `line-amount-recomputed` | `values` `1500.00`, line total recomputed | line `cbc:LineExtensionAmount` | valid | BR-CO-13 | BR-CO-10 | `recompute-xpath`/`-value`: the sum of the lines becomes 4500, so BR-CO-10 holds; `TaxExclusiveAmount` stays 4000 |
| `line-amount-recomputed-chain` | as before, and `TaxExclusiveAmount` recomputed from the line total | line `cbc:LineExtensionAmount` | valid | BR-CO-15 | BR-CO-10 BR-CO-13 | two pairs in order; now the total with VAT (4675) no longer matches |
| `line-amount-decimals` | `values` `1000.001` | line `cbc:LineExtensionAmount` | valid | BR-DEC-23 UBL-DT-01 | BR-CO-10 | BR-CO-10 rounds the sum to two decimals |
| `item-description-twice` | `duplicate` | `cbc:Description` | valid | UBL-SR-50 | | `0..n` in UBL, `count(...) <= 1` in the binding |
| `item-name-missing` | `remove` | item `cbc:Name` | valid | BR-25 | | |
| `line-vat-rate-zero` | `values` `0` | line 1 `cbc:Percent` | valid | BR-S-05 BR-S-08 | | `(cbc:Percent) > 0`; 25 % lines sum 500 |

"unchanged" is the flag `schematron-unchanged`: exactly the rules that fire for the invoice without mutations (none)
must fire - the claim of declarations that change only how the content is written.

## Step 4 - Run

```bash
examples/en16931-ubl/run.sh   # write the 102 documents and xmlperm-report.json to target/ubl-tc434-example4-annotated
```

The JSON report (see the wiki page "Report") lists per document the mutation, the XSD verdict with its errors and
the fired Schematron rules - e.g. for `spec-id-missing` the fired rule `BR-01` with its location and text.

Result: 43 declarations, 102 documents, **all 102 meet their expectations** (XSD and Schematron), in about
1.5 seconds including the Schematron conversion.

Checks that the result is real:

* The fired rule IDs in the report match the derived ones document by document, including the cases where a
  rule must *not* fire (`line-amount-decimals`, `line-amount-recomputed`, `vat-total-currency`, `currency-other`).
* Negative control: a copy with two deliberately wrong claims (`spec-id-missing` claiming BR-02,
  `line-remove` claiming `schema-invalid`) reports exactly those two documents as failures.
* The encoded variants were written in their encoding (UTF-16 starts with `FE FF`) and both validators read
  them correctly.

## Step 5 - Annotate automatically

Instead of writing the declarations by hand, `annotate.sh` creates them with the schema and Schematron coverage
(`coverage` with the XSDs and the EN 16931 Schematron) for every source invoice in `xml/`, and runs the result:

```bash
examples/en16931-ubl/annotate.sh   # covered/<name>-covered.xml, documents and JSON reports in target/<name>-covered
examples/en16931-ubl/check.sh      # check covered/*.xml again against XSD and Schematron; xmlperm-report.json in the current folder
```

### `example1.xml`

A few seconds. Of the 982 assertions:

| Status | Count | Examples |
|--------|-------|----------|
| covered | 723 | 663 of the 678 `UBL-CR-*` warnings (`not(p)`, see below), the sums BR-CO-10, BR-CO-13, BR-CO-14 and BR-CO-16 (equations, see below), compound tests (see below) such as BR-04, BR-22, BR-23, BR-CL-01, BR-CL-10, BR-S-10, UBL-SR-25/53/58/59, and BR-01, BR-02, BR-05 to BR-14, BR-21, BR-25 to BR-27, BR-45, BR-47, BR-50, BR-57, BR-CO-04, BR-DEC-09 ... BR-DEC-23, BR-CL-03/04/14/16/17/18/23, UBL-SR-24/26/42/48/50, UBL-DT-01, BR-S-05 |
| only schema-invalid documents | 12 | BR-03, BR-15, BR-24, BR-46, BR-49 (UBL requires the element, and empty is no valid date or amount), UBL-SR-09/11/12/15/16/27/57 (UBL allows the element once) |
| not reachable | 119 | the rules of the VAT categories other than `S`, allowances and charges, payee, ... - not in this invoice |
| not supported | 128 | arithmetic with variables or tolerances (BR-CO-15, BR-S-08, BR-CO-17, BR-S-09), compound tests where no part of the branch that holds has a known form (49, e.g. the VAT category rules BR-AE-01 ...) or where changing a part makes another branch hold (BR-CO-03, UBL-SR-51), counts and decimals without a mutation at the first context node, the `UBL-DT-*` rules `not(//@a)`, and the `UBL-CR-*` warnings with `//` where no element of the path is in the invoice or that name an element that is not allowed there (see F7) |
| not confirmed | 0 | |

The result has 1002 declarations and 1986 documents; `check` with the XSD and the Schematron meets all
expectations. Claims on mutations of the schema coverage are written by splitting the declaration, e.g.

```xml
<?xmlperm mutator="occurrence" min="0" max="1" variants="count 0" schematron-invalid="BR-01" id="coverage-1a"?>
<?xmlperm mutator="occurrence" min="0" max="1" variants="count 2" id="coverage-1b"?>
```

and the other mutations are new declarations, e.g.
`<?xmlperm mutator="empty" schematron-invalid="BR-02" description="[BR-02]-An Invoice shall have an Invoice number (BT-1)." id="sch-coverage-7"?>`.

The `UBL-CR-*` warnings forbid elements and attributes that EN 16931 does not use (`not(p)`). For each, the
deepest existing element of the path gets the missing rest, built from the XML Schema with its required
content, inserted where the content model allows it - or the missing attribute. A required wildcard gets an
element of the namespace `urn:xmlperm:wildcard`:

```xml
<?xmlperm mutator="insert" xml='<ns1:UBLExtensions xmlns:ns1="urn:oasis:names:specification:ubl:schema:xsd:CommonExtensionComponents-2" xmlns:ns2="urn:xmlperm:wildcard"><ns1:UBLExtension><ns1:ExtensionContent><ns2:XmlPermWildcard/></ns1:ExtensionContent></ns1:UBLExtension></ns1:UBLExtensions>' position="before" schematron-invalid="UBL-CR-001" description="[UBL-CR-001]-A UBL invoice should not include extensions" id="sch-coverage-23"?>
<?xmlperm mutator="insert" xml="<cbc:TierRatePercent>1</cbc:TierRatePercent>" position="before" schematron-invalid="UBL-CR-603" description="[UBL-CR-603]-A UBL invoice should not include the InvoiceLine Item ClassifiedTaxCategory TierRatePercent" id="sch-coverage-620"?>
```

Every such document is validated against the XSD before its claim is written, like all other candidates.

The sums are equations `p = expression`, often one per branch of an `or` with guards (BR-CO-13 has four,
depending on allowance and charge totals). The branch whose equation holds for the invoice is taken; the first
number whose change changes the expression is found by trying, and is increased by one twice: as it is (the rule
must fire) and with `p` recomputed from the expression of the rule (it must not fire):

```xml
<?xmlperm mutator="values" values="1001.00" recompute-xpath="/Invoice/cac:LegalMonetaryTotal/cbc:LineExtensionAmount" recompute-value="/Invoice/cac:LegalMonetaryTotal ! (xs:decimal(round(sum(//(cac:InvoiceLine|cac:CreditNoteLine)/xs:decimal(cbc:LineExtensionAmount)) * 10 * 10) div 100))" schematron-valid="BR-CO-10" description="[BR-CO-10]-Sum of Invoice line net amount (BT-106) = Σ Invoice line net amount (BT-131)." id="sch-coverage-2"?>
```

The expression is the right side of the rule's test, evaluated at the rule context; the document declaration gets
`xpath-version="3.1"`.

Compound tests are split into the branches of a top-level `or` and their parts joined with `and`. If exactly one
branch holds for the invoice, the parts of it with a known form get their mutations: breaking such a part makes
the whole test false, keeping it true keeps the test true. BR-CL-01 - `(self::cbc:InvoiceTypeCode and <code list>)
or (self::cbc:CreditNoteTypeCode and <code list>)` - gets the code list mutations of the invoice branch. Like all
candidates, the claims are only written if the Schematron confirms them; where a change of a part makes another
branch hold (BR-CO-03: "not both"), nothing is claimed.

### Compared with the hand annotation

The rules that must fire, by rule ID (the hand annotation of step 3 against the generated `example1-covered.xml`):

| | Rules | Why |
|-|-------|-----|
| Both | BR-01, BR-02, BR-06, BR-07, BR-09, BR-11, BR-21, BR-25, BR-27, BR-57, BR-CL-01, BR-CL-04, BR-CL-10, BR-CL-14, BR-CL-16, BR-CL-23, BR-CO-10, BR-CO-13, BR-CO-14, BR-CO-16, BR-DEC-14, BR-DEC-23, BR-S-05, UBL-DT-01, UBL-SR-50 (25) | Presence, code lists, decimals, comparisons, counts, the sums with an equation and compound tests |
| Only by hand | BR-49 | The claim is on a schema-invalid document (`PaymentMeansCode` is required by UBL) - the generator claims nothing for those, the Schematron is not checked for them |
| | BR-CO-09 | A code list over `substring(cbc:CompanyID, 1, 2)`, not over the value |
| | BR-CO-15, BR-S-08 | Sums with variables (`every $Currency in ...`, `every $rate in ...`) |
| | BR-CO-17, BR-S-09 | Tolerances (`abs(...) - 1 < ... and abs(...) + 1 > ...`), no equation |
| Only generated | BR-04, BR-05, BR-08, BR-10, BR-12, BR-13, BR-14, BR-22, BR-23, BR-26, BR-45, BR-47, BR-48, BR-50, BR-61, BR-CL-03, BR-CL-17, BR-CL-18, BR-CO-04, BR-CO-11, BR-CO-12, BR-DEC-09, BR-DEC-12, BR-DEC-18, BR-DEC-19, BR-DEC-20, BR-S-10, UBL-SR-24, UBL-SR-25, UBL-SR-26, UBL-SR-42, UBL-SR-48, UBL-SR-53, UBL-SR-58, UBL-SR-59 (35) | Rules the hand annotation left out |
| | 663 `UBL-CR-*` | The hand annotation covers none of the absence warnings |

The rules that must not fire: both state valid codes (BR-CL-03, BR-CL-04) and consistent sums (BR-CO-10, BR-CO-13,
BR-CO-16 - by hand with `recompute-xpath`, generated from the rule's equation; the generator also BR-CO-14). Beyond
that the hand annotation states value-preserving changes (`char-ref`, `split-text`, other encodings, the lexical
forms of a total, the rounding of BR-CO-10), the generator the valid codes of every code list and the values at the
limits of comparisons. So the two complement each other: the generator covers the simple rules, the absence
warnings and the plain sums completely, the hand annotation the rules with variables and tolerances and the rules the
analysis does not understand.

### `example2-bad.xml` - a bad example

The input itself breaks EN 16931: no `cbc:CustomizationID` and the currency `EURO`. The coverage reports

```
[warn] ... The input fires the Schematron rule(s) [BR-01, BR-CO-15, BR-CL-04] - they cannot be covered
Schematron coverage of 982 rule(s): covered 721, no id 0, fires on base 3, not reachable 119, unsupported 127, schema invalid 12, not confirmed 0
```

These three rules get the status "fires on base" and no claim - a claim that a rule fires proves nothing if it
fires anyway. All other rules are covered as for `example1.xml` (721 instead of 723: BR-01 and BR-CL-04 are among
the three). The run meets all 1963 expectations. The report shows the three rules under `baseDocument` -
`schematron` - `fired`, and in the 1148 schema-valid documents too - except where a mutation removes the cause: the document without
`cbc:DocumentCurrencyCode` (`occurrence`, count 0) fires neither BR-CL-04 nor BR-CO-15, and the document that
inserts the missing `cbc:CustomizationID` with a `schemeID` for UBL-CR-648 does not fire BR-01.

## Findings

### F1 - SchXslt2 output cannot be read by ph-schematron 11.0.0 (fixed in 11.1.0)

Fixed in ph-schematron 11.1.0-SNAPSHOT (`deeb1f17`, "Updated SVRL structures for SchXslt output"). Checked
2026-11-22: the hand annotated invoice (102 documents) and `covered/example1-covered.xml` (1941 documents) meet all
expectations with `--sch-converter schxslt2`, and for each of the 1203 documents checked against the Schematron the
fired rule IDs are identical to the ISO converter, without any error. The scripts keep `--sch-converter iso`,
because this EN 16931 release targets the ISO skeleton. The original finding:

With the default `--sch-converter schxslt2`, every document in which a rule fires fails with
`cvc-complex-type.3.2.2: Attribut 'patternId' darf nicht in Element 'svrl:failed-assert' vorkommen` and
"The Schematron ... could not be applied". The bundled SchXslt2 1.11.3 (`content/transpile.xsl`, template
`schxslt:failed-assertion-attributes`) writes `ruleId` and `{local-name(../..)}Id` (= `patternId`) on
`svrl:failed-assert` whenever the rule or pattern has an `@id` - its own extension, declared in
`content/svrl-schxslt.rnc`. ph-schematron reads the SVRL with a validating JAXB unmarshaller against
`external/schemas/svrl.xsd`, which does not allow these attributes.

* The XMLPerm tests did not catch it, because their Schematrons have no `pattern/@id`.
* The baseline in step 2 passed with SchXslt2 only because nothing fired.
* Workaround with 11.0.0: `--sch-converter iso`.
* The fix belongs in ph-schematron, not in XMLPerm: described with a minimal reproduction in
  `../ph-schematron/docs/ISSUE-schxslt2-svrl-extensions.md` (also `ruleId`, `successful-report` and
  `schematronEdition` on `svrl:schematron-output` are affected).

### F2 - Schematron runtime errors do not fail the run (fixed 2026-11-22)

Fixed: the command line client checks the Schematron only for documents that are not invalid against the XML
Schema, and a Schematron that cannot be applied to a checked document fails it. The original finding:

Running the 1148 documents of the schema coverage (see below) through the Schematron: 312 documents make the
EN 16931 Schematron itself abort with dynamic errors, e.g. `FORG0001: '1,5' is not a valid xs:decimal` or
`XPTY0004: fn:normalize-space, argument 1: Required type is xs:string?, but supplied was a sequence of 2 items`.
All of them are schema-invalid documents (lexically invalid numbers, an element one time too often) - the
Schematron assumes schema-valid input, which is legitimate.

But the CLI prints `[error] ... could not be applied` and then `All 1148 document(s) ... meet their
expectations` with exit code 0, because `SchematronCheckResult.isExpectationMet` returns `true` for a
document without Schematron expectations, even if `error` is set. Not verified with Saxon whether it raises
the same errors (by the XPath rules it should: `xs:decimal('1,5')` is `FORG0001`).

### F3 - No expectation for "no rule fires"

Addressed (2026-11-22) by the flag `schematron-unchanged`: exactly the rules of the document without mutations
must fire. The four declarations above use it ("unchanged" in the table). The original finding:

For document-level invariants (`encoding`, `xml-declaration`, `char-ref`, `split-text`) the natural claim is
"the Schematron result is unchanged" or "nothing fires". There is only `schematron-valid` with a list of IDs,
so the declarations above list five representative IDs - a guess at what could break, not a proof.

### F4 - Schematron expectations are per declaration, not per variant

Addressed (2026-11-22) by the common key `variants`, which selects variants by name, so a declaration can be split
into parts with different claims - the Schematron coverage does that. The original finding:

`vat-subtotal-wrong` (`number mode="relative"` on 375.00): BR-S-09 and BR-CO-17 fire for 376, 374, 3750 and
0, but not for the negated value -375, because both tests use `abs()`. So only BR-CO-14 can be claimed for
the whole declaration. Mutators derive schema expectations per variant (`isKnownInvalid`), but there is no
equivalent for Schematron - which is expected, since a mutator cannot know the rules. Writing the claims by
hand therefore needs per-variant reasoning or one declaration per value.

### F5 - Lexical traps in EN 16931

The decimal rules (`BR-DEC-*`, `UBL-DT-01`) test the *lexical* form
(`string-length(substring-after(., '.')) <= 2`), all arithmetic rules the *value*. So `number mode="lexical"`
on 4675.00 creates `4675.000` (trailing zeros), which is the same value but fires BR-DEC-14 and UBL-DT-01.
That is exactly the kind of difference this tool is for; the declaration therefore only claims the value
rules (BR-CO-15, BR-CO-16) as not firing.

### F6 - Schema coverage works on real UBL

`coverage` with only the five XSDs (without `--sch`) on the unannotated invoice created 245 declarations (`occurrence` 125,
`xsi-type` 79, `number` 23, `remove` 15, `datetime` 3) and 1148 documents: 820 expected and confirmed invalid,
328 without expectation and valid - all 1148 meet their expectations. Through the Schematron (for information),
210 of these documents fire EN 16931 rules; the most frequent are BR-S-08, BR-CO-17, BR-S-09, BR-CO-10,
BR-CO-15.

The covered file states the schema in its declarations (`occurrence` with `min`/`max`, `number` with `type`,
`datetime` with `type`, the schema type in `description`) and names the schema files in
`<?xmlperm generated-from="UBL-Invoice-2.1.xsd, ..."?>`. Run without the XSD, it creates 914 documents: the
835 documents of all declarations except `xsi-type` are byte-identical to the run with the XSD and have the same
expectations; the 79 `xsi-type` declarations ("needs the schema" in their description) only create the unknown
type variant then, because base types are only known to be invalid from the schema.

### F7 - Three absence warnings can never fire

The absence analysis finds the declaration of every element of a `UBL-CR-*` path. Three paths name elements that
UBL 2.1 does not allow there, so the warnings never fire for a schema-valid invoice:

| Rule | Path | UBL 2.1 |
|------|------|---------|
| UBL-CR-629 | `(cac:InvoiceLine\|cac:CreditNoteLine)/cac:Price/cbc:ValidityPeriod` | `cac:ValidityPeriod` (aggregate) |
| UBL-CR-630 | `(cac:InvoiceLine\|cac:CreditNoteLine)/cac:Price/cbc:PriceList` | `cac:PriceList` (aggregate) |
| UBL-CR-651 | `cbc:SalesOrderID/@schemeID` at the invoice | `cbc:SalesOrderID` only in `cac:OrderReference` |

(UBL-CR-672, `cbc:CreditNoteTypeCode`, is reported for the same reason, but it is meant for credit notes.)

## Use as an integration test

The setup works, but these points have to be decided before it can run in the Maven build:

* **Location**: a separate module (e.g. `ph-xmlperm-it`, not in the BOM, like the CLI) that depends on the CLI
  or on xsd + schematron + the converters, running `InputProcessor` in-process like `CliRunner`.
* **Inputs**: all files are in this folder, so a test can read them directly (e.g. via a relative path
  from the module, or by copying them into its test resources). The EN 16931 files come from checkout
  `b17b269`, which is not a release tag - pin them to a release when updating.
* **Converter**: both work since ph-schematron 11.1.0 (F1) and give the same fired rules; the scripts use the ISO
  skeleton, which this EN 16931 release targets. A test could run both and compare them.
* **What to assert**: exit code 0, the number of documents (102), and - to catch silent changes - the fired
  rule IDs per document from the report, compared with a checked-in expectation.
* **More of the same**: the credit note example (`ubl-tc434-creditnote1.xml`) and a CII example with the CII
  Schematron would cover the other syntax and `cn:CreditNote` contexts.
