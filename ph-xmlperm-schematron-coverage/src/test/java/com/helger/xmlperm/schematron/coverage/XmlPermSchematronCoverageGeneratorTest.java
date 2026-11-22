/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.xmlperm.schematron.coverage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.io.resource.FileSystemResource;
import com.helger.phoxtrot.xpath.context.EXsdVersion;
import com.helger.schematron.model.PSSchema;
import com.helger.schematron.sch.SchematronResourceSCH;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermEngine;
import com.helger.xmlperm.core.XmlPermSerializer;
import com.helger.xmlperm.core.XmlPermSettings;
import com.helger.xmlperm.schematron.SchematronCheckResult;
import com.helger.xmlperm.schematron.XmlPermSchematronValidator;
import com.helger.xmlperm.xsd.EXsdVerdict;
import com.helger.xmlperm.xsd.XmlPermXPath31Evaluator;
import com.helger.xmlperm.xsd.XmlPermXsdTypeSource;
import com.helger.xmlperm.xsd.XmlPermXsdValidator;
import com.helger.xmlperm.xsd.XsdCheckResult;

/**
 * Test class for class {@link XmlPermSchematronCoverageGenerator}.
 *
 * @author Philip Helger
 */
public final class XmlPermSchematronCoverageGeneratorTest
{
  private static final Path BASE = Path.of ("src/test/resources/external");

  private static XmlPermSchematronCoverageResult _generate (final String sSchFile, final String sXsdFile, final String sXmlFile)
                                                                                                                                throws Exception
  {
    final File aSch = BASE.resolve (sSchFile).toFile ();
    final ICommonsList <String> aErrors = new CommonsArrayList <> ();
    final PSSchema aRules = XmlPermSchematronRules.read (new FileSystemResource (aSch), aErrors::add);
    assertNotNull (aErrors.toString (), aRules);
    final XmlPermXsdValidator aXsd = XmlPermXsdValidator.createFromFiles (List.of (BASE.resolve (sXsdFile)), EXsdVersion.V10);
    final XmlPermSchematronValidator aSchValidator = new XmlPermSchematronValidator (List.of (SchematronResourceSCH.builderFromFile (aSch)
                                                                                                                       .build ()));
    final XmlPermSchematronCoverageResult ret = new XmlPermSchematronCoverageGenerator (aXsd.getSchema (),
                                                                                       List.of (sXsdFile),
                                                                                       List.of (aRules),
                                                                                       aSchValidator).generate (Files.readAllBytes (BASE.resolve (sXmlFile)),
                                                                                                                sXmlFile);
    assertNotNull (ret.errors ().toString (), ret.document ());
    assertFalse (ret.errors ().toString (), ret.errors ().containsAtLeastOneError ());
    return ret;
  }

  private static XmlPermSchematronCoverageResult _generate (final String sSchFile) throws Exception
  {
    return _generate (sSchFile, "doc.xsd", "doc.xml");
  }

  /**
   * Run all documents of the generated document: every expectation must be met; the Schematron is
   * only checked for schema-valid documents.
   */
  private static void _assertAllExpectationsMet (final String sGenerated, final String sSchFile, final String sXsdFile)
                                                                                                                       throws Exception
  {
    final XmlPermXsdValidator aXsd = XmlPermXsdValidator.createFromFiles (List.of (BASE.resolve (sXsdFile)), EXsdVersion.V10);
    final XmlPermSchematronValidator aSchValidator = new XmlPermSchematronValidator (List.of (SchematronResourceSCH.builderFromFile (BASE.resolve (sSchFile)
                                                                                                                                         .toFile ())
                                                                                                                       .build ()));
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aXsd.getSchema ()))
                                                                           .setXPath31Evaluator (new XmlPermXPath31Evaluator ()));
    final XmlPermAnalysis aAnalysis = aEngine.analyze (sGenerated.getBytes (StandardCharsets.UTF_8), "generated.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsList <String> aNotMet = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aXsd.check (x);
      if (!aCheck.isExpectationMet ())
        aNotMet.add (x.getSuggestedFilename ("doc") + ": " + aCheck);
      if (aCheck.verdict () != EXsdVerdict.INVALID)
      {
        final SchematronCheckResult aSchCheck = aSchValidator.check (x, x.getAsBytes ());
        if (!aSchCheck.isExpectationMet ())
          aNotMet.add (x.getSuggestedFilename ("doc") + ": " + aSchCheck);
      }
    });
    assertTrue (aNotMet.toString (), aNotMet.isEmpty ());
  }

  @Test
  public void testCompound () throws Exception
  {
    final XmlPermSchematronCoverageResult aResult = _generate ("compound.sch", "doc.xsd", "doc.xml");
    final ICommonsList <String> aStatus = new CommonsArrayList <> ();
    for (final SchematronAssertCoverage aAssert : aResult.asserts ())
      aStatus.add (aAssert.id () + " " + aAssert.status () + (aAssert.detail () == null ? "" : " - " + aAssert.detail ()));
    assertEquals (List.of (
                           // The first branch holds: removing the code makes both false
                           "C-01 COVERED",
                           "C-02 UNSUPPORTED - No part of the branch that holds has a supported form",
                           // Breaking either part of the conjunction
                           "C-03 COVERED",
                           // The code list of the branch whose guard holds
                           "C-04 COVERED",
                           // Every change of a part makes another branch hold
                           "C-05 UNSUPPORTED - No change of a part of the branch that holds makes the test false - another branch holds then",
                           "C-06 UNSUPPORTED - More than one branch of the test holds for the instance"),
                  aStatus);
    final String sGenerated = XmlPermSerializer.getAsString (aResult.document ());
    for (final String s : new String [] { "<?xmlperm mutator=\"values\" values=\"B\" schematron-valid=\"C-04\"",
                                          "<?xmlperm mutator=\"values\" values=\"a, X, AX, XXX-INVALID\" schematron-invalid=\"C-04\"" })
      assertTrue (s + " in " + sGenerated, sGenerated.contains (s));
    _assertAllExpectationsMet (sGenerated, "compound.sch", "doc.xsd");
  }

  @Test
  public void testEquations () throws Exception
  {
    final XmlPermSchematronCoverageResult aResult = _generate ("sum.sch", "sum.xsd", "sum.xml");
    final ICommonsList <String> aStatus = new CommonsArrayList <> ();
    for (final SchematronAssertCoverage aAssert : aResult.asserts ())
      aStatus.add (aAssert.id () + " " + aAssert.status () + (aAssert.detail () == null ? "" : " - " + aAssert.detail ()));
    assertEquals (List.of ("S-01 COVERED",
                           // The second branch holds: there is no charge
                           "S-02 COVERED",
                           "S-03 UNSUPPORTED - The test uses variables",
                           // No equation holds; as compound test the removal of the required total is schema-invalid
                           "S-04 SCHEMA_INVALID",
                           "S-05 UNSUPPORTED - No value was found whose change changes the expression '30'"),
                  aStatus);

    final String sGenerated = XmlPermSerializer.getAsString (aResult.document ());
    for (final String s : new String [] {
                                          // The first amount is the first value that changes the sum; the
                                          // Schematron prefix is not bound in the instance, so it becomes an
                                          // EQName
                                          "<?xmlperm mutator=\"values\" values=\"11.00\" recompute-xpath=\"/Doc/Total\" recompute-value=\"/Doc ! (sum(Q{urn:s}Line/xs:decimal(Q{urn:s}Amount)))\" schematron-valid=\"S-01\"",
                                          // The total is the input of the active branch
                                          "<?xmlperm mutator=\"values\" values=\"31.00\" recompute-xpath=\"/Doc/Grand\" recompute-value=\"/Doc ! (xs:decimal(Q{urn:s}Total))\" schematron-valid=\"S-02\"",
                                          // Recomputed values need XPath 3.1
                                          "xpath-version=\"3.1\"?>" })
      assertTrue (s + " in " + sGenerated, sGenerated.contains (s));
    // The plain change must fire - as an own declaration or as a claim on a variant of the schema coverage
    assertTrue (sGenerated, sGenerated.contains ("schematron-invalid=\"S-01") || sGenerated.contains ("S-01 S-02") || sGenerated.contains ("S-02 S-01"));
    _assertAllExpectationsMet (sGenerated, "sum.sch", "sum.xsd");
  }

  @Test
  public void testAbsence () throws Exception
  {
    final XmlPermSchematronCoverageResult aResult = _generate ("absence.sch", "absence.xsd", "absence.xml");
    final ICommonsList <String> aStatus = new CommonsArrayList <> ();
    for (final SchematronAssertCoverage aAssert : aResult.asserts ())
      aStatus.add (aAssert.id () + " " + aAssert.status () + (aAssert.detail () == null ? "" : " - " + aAssert.detail ()));
    assertEquals (List.of ("A-01 COVERED",
                           "A-02 COVERED",
                           "A-03 COVERED",
                           "A-04 COVERED",
                           "A-05 COVERED",
                           // B next to A violates the choice: the document is schema-invalid
                           "A-06 SCHEMA_INVALID",
                           "A-07 UNSUPPORTED - A required wildcard with processContents 'strict' is not supported",
                           "A-08 UNSUPPORTED - No element of the path '//t:Missing/t:X' exists, so the place of the missing elements is unknown",
                           "A-09 UNSUPPORTED - The element 't:Unknown' is not declared in the content of 'Doc'"),
                  aStatus);

    final String sGenerated = XmlPermSerializer.getAsString (aResult.document ());
    for (final String s : new String [] {
                                          // Before the first child element that comes later in the sequence
                                          "<?xmlperm mutator=\"insert\" xml=\"<Opt>1</Opt>\" position=\"before\" schematron-invalid=\"A-01\"",
                                          // The required attribute and child elements are built too
                                          "<?xmlperm mutator=\"insert\" xml='<Party type=\"x\"><Name>1</Name><Address><Street>1</Street><Country>DE</Country></Address></Party>' position=\"before\" schematron-invalid=\"A-02\"",
                                          // Into the first line, after its last child
                                          "<?xmlperm mutator=\"insert\" xml=\"<Note>1</Note>\" position=\"after\" schematron-invalid=\"A-03\"",
                                          "<?xmlperm mutator=\"insert\" attribute=\"scheme\" value=\"1\" schematron-invalid=\"A-04\"",
                                          "<?xmlperm mutator=\"insert\" xml=\"<Tail>2026-01-01</Tail>\" position=\"after\" schematron-invalid=\"A-05\"" })
      assertTrue (s + " in " + sGenerated, sGenerated.contains (s));
    _assertAllExpectationsMet (sGenerated, "absence.sch", "absence.xsd");
  }

  @Test
  public void testLimitsAndDuplicateIDs () throws Exception
  {
    final XmlPermSchematronCoverageResult aResult = _generate ("limits.sch");
    final ICommonsList <String> aStatus = new CommonsArrayList <> ();
    for (final SchematronAssertCoverage aAssert : aResult.asserts ())
      aStatus.add (aAssert.id () + " " + aAssert.status () + (aAssert.detail () == null ? "" : " - " + aAssert.detail ()));
    assertEquals (List.of ("L-01 UNSUPPORTED - The limit 1001 of the COUNT test is larger than 1000",
                           "L-02 UNSUPPORTED - The limit 99999999999 of the COUNT test is larger than 1000",
                           "L-03 UNSUPPORTED - The limit 101 of the DECIMALS test is larger than 100",
                           "L-04 COVERED",
                           "D-01 COVERED",
                           "D-01 COVERED"),
                  aStatus);
    final String sErrors = aResult.errors ().toString ();
    assertTrue (sErrors, sErrors.contains ("The Schematron rule ID(s) [D-01] are used by more than one assertion or report"));
    assertTrue (XmlPermSerializer.getAsString (aResult.document ())
                                 .contains ("<?xmlperm mutator=\"values\" values=\"10.5" + "0".repeat (100) + "\" schematron-invalid=\"L-04\""));
  }

  @Test
  public void testNoRules () throws Exception
  {
    final XmlPermSchematronCoverageResult aResult = _generate ("empty.sch");
    assertTrue (aResult.asserts ().isEmpty ());
    final String sErrors = aResult.errors ().toString ();
    assertTrue (sErrors, sErrors.contains ("The Schematrons contain no assertions or reports"));
  }

  @Test
  public void testGenerateAndRun () throws Exception
  {
    final File aSch = BASE.resolve ("doc.sch").toFile ();
    final ICommonsList <String> aErrors = new CommonsArrayList <> ();
    final PSSchema aRules = XmlPermSchematronRules.read (new FileSystemResource (aSch), aErrors::add);
    assertNotNull (aErrors.toString (), aRules);
    final XmlPermXsdValidator aXsd = XmlPermXsdValidator.createFromFiles (List.of (BASE.resolve ("doc.xsd")), EXsdVersion.V10);
    final XmlPermSchematronValidator aSchValidator = new XmlPermSchematronValidator (List.of (SchematronResourceSCH.builderFromFile (aSch)
                                                                                                                       .build ()));
    final XmlPermSchematronCoverageResult aResult = new XmlPermSchematronCoverageGenerator (aXsd.getSchema (),
                                                                                           List.of ("doc.xsd"),
                                                                                           List.of (aRules),
                                                                                           aSchValidator).generate (Files.readAllBytes (BASE.resolve ("doc.xml")),
                                                                                                                    "doc.xml");
    assertNotNull (aResult.errors ().toString (), aResult.document ());
    assertFalse (aResult.errors ().toString (), aResult.errors ().containsAtLeastOneError ());

    // The status of every assertion
    final ICommonsMap <String, ESchematronCoverageStatus> aStatus = new CommonsLinkedHashMap <> ();
    for (final SchematronAssertCoverage aAssert : aResult.asserts ())
      aStatus.put (aAssert.id () == null ? "no ID" : aAssert.id (), aAssert.status ());
    final ICommonsMap <String, ESchematronCoverageStatus> aExpected = new CommonsLinkedHashMap <> ();
    for (final String s : new String [] { "R-01", "R-02", "R-03", "R-04", "R-05", "R-06", "R-07" })
      aExpected.put (s, ESchematronCoverageStatus.COVERED);
    aExpected.put ("R-08", ESchematronCoverageStatus.UNSUPPORTED);
    aExpected.put ("no ID", ESchematronCoverageStatus.NO_ID);
    aExpected.put ("R-11", ESchematronCoverageStatus.UNSUPPORTED);
    aExpected.put ("R-12", ESchematronCoverageStatus.FIRES_ON_BASE);
    aExpected.put ("R-14", ESchematronCoverageStatus.COVERED);
    aExpected.put ("R-13", ESchematronCoverageStatus.NOT_REACHABLE);
    aExpected.put ("R-09", ESchematronCoverageStatus.NOT_REACHABLE);
    assertEquals (aExpected, aStatus);

    final String sGenerated = XmlPermSerializer.getAsString (aResult.document ());
    for (final String s : new String [] {
                                          // The removal of the optional Code is a variant of the XML Schema coverage: split.
                                          // It also fires R-03, but only R-01 derives the removal
                                          "<?xmlperm mutator=\"occurrence\" min=\"0\" max=\"1\" variants=\"count 0\" schematron-invalid=\"R-01\" id=\"coverage-2a\"?>",
                                          "<?xmlperm mutator=\"occurrence\" min=\"0\" max=\"1\" variants=\"count 2\" id=\"coverage-2b\"?>",
                                          // One note exactly: the removal is merged, the second note is schema-invalid
                                          "<?xmlperm mutator=\"occurrence\" min=\"0\" max=\"1\" variants=\"count 0\" schematron-invalid=\"R-07\" id=\"coverage-8a\"?>",
                                          // The empty ID is new; removing the required ID is schema-invalid and not claimed
                                          "<?xmlperm mutator=\"empty\" schematron-invalid=\"R-02\" description=\"R-02: The ID must not be empty\" id=\"sch-coverage-",
                                          // The code list: valid codes must not fire, values outside must fire
                                          "<?xmlperm mutator=\"values\" values=\"B, C\" schematron-valid=\"R-03\"",
                                          "<?xmlperm mutator=\"values\" values=\"a, X, AX, XXX-INVALID\" schematron-invalid=\"R-03\"",
                                          "<?xmlperm mutator=\"values\" values=\"10.500\" schematron-invalid=\"R-04\"",
                                          "<?xmlperm mutator=\"values\" values=\"-1\" schematron-invalid=\"R-05\"",
                                          "<?xmlperm mutator=\"values\" values=\"0\" schematron-valid=\"R-05\"",
                                          // xs:decimal (p) <= n: beyond and at the limit
                                          "<?xmlperm mutator=\"values\" values=\"1001\" schematron-invalid=\"R-14\"",
                                          "<?xmlperm mutator=\"values\" values=\"1000\" schematron-valid=\"R-14\"",
                                          "<?xmlperm mutator=\"duplicate\" count=\"2\" schematron-invalid=\"R-06\"",
                                          "<?xmlperm generated-from=\"doc.xsd\"?>" })
      assertTrue (s + " in " + sGenerated, sGenerated.contains (s));

    // Every expectation of the generated document is met; the Schematron is only checked for
    // schema-valid documents
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aXsd.getSchema ()))
                                                                           .setXPath31Evaluator (new XmlPermXPath31Evaluator ()));
    final XmlPermAnalysis aAnalysis = aEngine.analyze (sGenerated.getBytes (StandardCharsets.UTF_8), "generated.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsList <String> aNotMet = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aXsd.check (x);
      if (!aCheck.isExpectationMet ())
        aNotMet.add (x.getSuggestedFilename ("doc") + ": " + aCheck);
      if (aCheck.verdict () != EXsdVerdict.INVALID)
      {
        final SchematronCheckResult aSchCheck = aSchValidator.check (x, x.getAsBytes ());
        if (!aSchCheck.isExpectationMet ())
          aNotMet.add (x.getSuggestedFilename ("doc") + ": " + aSchCheck);
      }
    });
    assertTrue (aNotMet.toString (), aNotMet.isEmpty ());
  }
}
