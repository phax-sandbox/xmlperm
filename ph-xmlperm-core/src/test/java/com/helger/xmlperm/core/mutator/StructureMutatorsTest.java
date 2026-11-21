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
package com.helger.xmlperm.core.mutator;

import static com.helger.xmlperm.core.XmlPermTestHelper.assertResults;
import static com.helger.xmlperm.core.XmlPermTestHelper.assertSingleError;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.IError;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermSettings;
import com.helger.xmlperm.core.XmlPermTestHelper;

/**
 * Test class for {@link DuplicateMutator}, {@link MoveMutator} and {@link ReorderMutator}.
 *
 * @author Philip Helger
 */
public final class StructureMutatorsTest
{
  private static final String ABC = "<r>\n  <a/>\n  <b/>\n  <c/>\n</r>";
  private static final String ACB = "<r>\n  <a/>\n  <c/>\n  <b/>\n</r>";
  private static final String BAC = "<r>\n  <b/>\n  <a/>\n  <c/>\n</r>";
  private static final String BCA = "<r>\n  <b/>\n  <c/>\n  <a/>\n</r>";
  private static final String CAB = "<r>\n  <c/>\n  <a/>\n  <b/>\n</r>";
  private static final String CBA = "<r>\n  <c/>\n  <b/>\n  <a/>\n</r>";

  @Test
  public void testDuplicate ()
  {
    assertResults ("<r>\n  <?xmute mutator=\"duplicate\" count=\"1,2\"?>\n  <a x=\"1\"><b/></a>\n</r>",
                   "<r>\n  <a x=\"1\"><b/></a>\n  <a x=\"1\"><b/></a>\n</r>",
                   "<r>\n  <a x=\"1\"><b/></a>\n  <a x=\"1\"><b/></a>\n  <a x=\"1\"><b/></a>\n</r>");
    assertResults ("<r><?xmute mutator=\"duplicate\" node=\"comment\"?><!--c--><a/></r>", "<r><!--c--><!--c--><a/></r>");
    assertSingleError ("<?xmute mutator=\"duplicate\"?><r/>", "root element cannot be duplicated");
    assertSingleError ("<r><?xmute mutator=\"duplicate\" count=\"0\"?><a/></r>", "An integer >= 1 is required");
  }

  @Test
  public void testOccurrence ()
  {
    // Two of three siblings: min - 1, min, max, max + 1; other elements are not counted
    final String sXML = "<r><?xmute mutator=\"occurrence\" min=\"1\" max=\"3\"?>\n  <a>1</a>\n  <a>2</a>\n  <b/>\n</r>";
    assertResults (sXML,
                   "<r>\n  <b/>\n</r>",
                   "<r>\n  <a>1</a>\n  <b/>\n</r>",
                   "<r>\n  <a>1</a>\n  <a>2</a>\n  <a>2</a>\n  <b/>\n</r>",
                   "<r>\n  <a>1</a>\n  <a>2</a>\n  <a>2</a>\n  <a>2</a>\n  <b/>\n</r>");
    // Counts outside min and max are known invalid
    final XmlPermAnalysis aAnalysis = XmlPermTestHelper.analyze (sXML, new XmlPermSettings ());
    final ICommonsList <Boolean> aKnownInvalid = aAnalysis.getAllDeclarations ()
                                                          .getFirstOrNull ()
                                                          .getAllTargets ()
                                                          .getFirstOrNull ()
                                                          .getAllVariants ()
                                                          .getAllMapped (x -> Boolean.valueOf (x.isKnownInvalid ()));
    assertEquals ("[true, false, false, true]", aKnownInvalid.toString ());

    // Unbounded and explicit counts; the current count is skipped
    assertResults ("<r><?xmute mutator=\"occurrence\" max=\"unbounded\" counts=\"1,2\"?><a/></r>", "<r><a/><a/></r>");
    // Namespaces count
    assertResults ("<r xmlns:p=\"urn:p\"><?xmute mutator=\"occurrence\" counts=\"0\"?><p:a/><a/></r>",
                   "<r xmlns:p=\"urn:p\"><a/></r>");

    assertSingleError ("<r><?xmute mutator=\"occurrence\"?><a/></r>", "At least one of the keys");
    assertSingleError ("<r><?xmute mutator=\"occurrence\" max=\"0\"?><a/></r>", "An integer >= 1 or 'unbounded'");
    assertSingleError ("<r><?xmute mutator=\"occurrence\" min=\"3\" max=\"2\"?><a/></r>", "is larger than");
    assertSingleError ("<?xmute mutator=\"occurrence\" counts=\"2\"?><r/>", "root element");
  }

  @Test
  public void testNil ()
  {
    assertResults ("<r><?xmute mutator=\"nil\"?><a x=\"1\">text<b/></a></r>",
                   "<r><a xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" x=\"1\" xsi:nil=\"true\"/></r>",
                   "<r><a xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" x=\"1\" xsi:nil=\"true\">text<b/></a></r>",
                   "<r><a xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" x=\"1\" xsi:nil=\"false\">text<b/></a></r>");
    // An XSI prefix in scope is reused, an empty element has no "with content" variant
    assertResults ("<r xmlns:i=\"http://www.w3.org/2001/XMLSchema-instance\"><?xmute mutator=\"nil\"?><a/></r>",
                   "<r xmlns:i=\"http://www.w3.org/2001/XMLSchema-instance\"><a i:nil=\"true\"/></r>",
                   "<r xmlns:i=\"http://www.w3.org/2001/XMLSchema-instance\"><a i:nil=\"false\"/></r>");
    // A prefix "xsi" bound to another namespace is not used
    assertResults ("<r xmlns:xsi=\"urn:other\"><?xmute mutator=\"nil\" nillable=\"true\"?><a/></r>",
                   "<r xmlns:xsi=\"urn:other\"><a xmlns:xsi1=\"http://www.w3.org/2001/XMLSchema-instance\" xsi1:nil=\"true\"/></r>",
                   "<r xmlns:xsi=\"urn:other\"><a xmlns:xsi1=\"http://www.w3.org/2001/XMLSchema-instance\" xsi1:nil=\"false\"/></r>");

    // Known invalid: with content always, everything for a non-nillable element
    final ICommonsList <Boolean> aUnknown = _getKnownInvalid ("<r><?xmute mutator=\"nil\"?><a>t</a></r>");
    assertEquals ("[false, true, false]", aUnknown.toString ());
    assertEquals ("[true, true, true]", _getKnownInvalid ("<r><?xmute mutator=\"nil\" nillable=\"false\"?><a>t</a></r>").toString ());
    assertEquals ("[false, true, false]", _getKnownInvalid ("<r><?xmute mutator=\"nil\" nillable=\"true\"?><a>t</a></r>").toString ());
  }

  private static ICommonsList <Boolean> _getKnownInvalid (final String sXML)
  {
    return XmlPermTestHelper.analyze (sXML, new XmlPermSettings ())
                            .getAllDeclarations ()
                            .getFirstOrNull ()
                            .getAllTargets ()
                            .getFirstOrNull ()
                            .getAllVariants ()
                            .getAllMapped (x -> Boolean.valueOf (x.isKnownInvalid ()));
  }

  @Test
  public void testNamespace ()
  {
    assertResults ("<p:r xmlns:p=\"urn:p\" xmlns=\"urn:d\"><?xmute mutator=\"namespace\"?><p:a><b/><p:c/></p:a></p:r>",
                   "<p:r xmlns:p=\"urn:p\" xmlns=\"urn:d\"><ns1:a xmlns:ns1=\"urn:p\"><b/><p:c/></ns1:a></p:r>",
                   // Unprefixed descendants keep their namespace
                   "<p:r xmlns:p=\"urn:p\" xmlns=\"urn:d\"><a xmlns=\"urn:p\"><b xmlns=\"urn:d\"/><p:c/></a></p:r>",
                   "<p:r xmlns:p=\"urn:p\" xmlns=\"urn:d\"><p:a xmlns:p=\"urn:p/\"><b/><p:c xmlns:p=\"urn:p\"/></p:a></p:r>");
    // A declaration on the element moves to the root. The old declaration stays where the prefix changes,
    // because QName valued content (e.g. xsi:type) may still use it
    assertResults ("<r><?xmute mutator=\"namespace\"?><x:a xmlns:x=\"urn:x\"/></r>",
                   "<r><ns1:a xmlns:x=\"urn:x\" xmlns:ns1=\"urn:x\"/></r>",
                   "<r><a xmlns:x=\"urn:x\" xmlns=\"urn:x\"/></r>",
                   "<r xmlns:x=\"urn:x\"><x:a/></r>",
                   "<r><x:a xmlns:x=\"urn:x/\"/></r>");
    // No namespace: only the other namespace
    assertResults ("<r><?xmute mutator=\"namespace\"?><a/></r>", "<r><a xmlns=\"urn:xmlperm:other\"/></r>");
  }

  @Test
  public void testDoctype ()
  {
    assertResults ("<?xmute mutator=\"doctype\"?><p:r xmlns:p=\"urn:p\"><a/></p:r>",
                   "<!DOCTYPE p:r>\n<p:r xmlns:p=\"urn:p\"><a/></p:r>",
                   "<!DOCTYPE p:r [<!ELEMENT p:r ANY>]>\n<p:r xmlns:p=\"urn:p\"><a/></p:r>",
                   "<!DOCTYPE p:r [<!ENTITY xmlperm \"xmlperm\">]>\n<p:r xmlns:p=\"urn:p\">&xmlperm;<a/></p:r>",
                   "<!DOCTYPE p:r [<!ENTITY xmlperm SYSTEM \"urn:xmlperm:xxe-probe\">]>\n<p:r xmlns:p=\"urn:p\">&xmlperm;<a/></p:r>",
                   "<!DOCTYPE p:r SYSTEM \"urn:xmlperm:dtd-probe\">\n<p:r xmlns:p=\"urn:p\"><a/></p:r>",
                   "<!DOCTYPE p:r [<!ENTITY % xmlperm \"\">%xmlperm;]>\n<p:r xmlns:p=\"urn:p\"><a/></p:r>");
    assertSingleError ("<r><?xmute mutator=\"doctype\"?><a/></r>", "requires the root element");
  }

  @Test
  public void testXsiType ()
  {
    // The declaration binds xs; the element does not, so the prefix is declared on it
    final String sB = "<b xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"><?xmute mutator=\"xsi-type\" types=\"xs:string\" xpath=\"/r/a\"?></b>";
    assertResults ("<r>" + sB + "<a/></r>",
                   "<r><b xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"/><a xmlns:t=\"http://www.w3.org/2001/XMLSchema\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" xsi:type=\"t:string\"/></r>",
                   "<r><b xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"/><a xmlns:t=\"urn:xmlperm:unknown\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" xsi:type=\"t:UnknownType\"/></r>");
    // Bound prefixes are reused, an existing xsi:type is replaced and removed
    final String sXSI = "xmlns:p=\"urn:p\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"";
    assertResults ("<r " + sXSI + "><?xmute mutator=\"xsi-type\" types=\"p:T2\"?><a xsi:type=\"p:T1\"/></r>",
                   "<r " + sXSI + "><a xsi:type=\"p:T2\"/></r>",
                   "<r " + sXSI + "><a xmlns:t=\"urn:xmlperm:unknown\" xsi:type=\"t:UnknownType\"/></r>",
                   "<r " + sXSI + "><a/></r>");
    assertSingleError ("<r><?xmute mutator=\"xsi-type\" types=\"q:T\"?><a/></r>", "is not bound");
  }

  @Test
  public void testAttributeOrder ()
  {
    final ICommonsList <String> aResults = XmlPermTestHelper.generate ("<r><?xmute mutator=\"attribute-order\"?><a x=\"1\" y=\"2\" z=\"3\"/></r>");
    assertEquals (2, aResults.size ());
    assertEquals ("<r><a z=\"3\" y=\"2\" x=\"1\"/></r>", aResults.get (0));
    // Random, but neither the original nor the reverse order
    assertTrue (aResults.get (1), aResults.get (1).matches ("<r><a( [xyz]=\"[123]\"){3}/></r>"));
    assertNotEquals ("<r><a x=\"1\" y=\"2\" z=\"3\"/></r>", aResults.get (1));
    assertNotEquals (aResults.get (0), aResults.get (1));
    // Two attributes: only the reverse order; namespace declarations keep their place
    assertResults ("<r><?xmute mutator=\"attribute-order\"?><a xmlns:p=\"urn:p\" p:x=\"1\" y=\"2\"/></r>",
                   "<r><a xmlns:p=\"urn:p\" y=\"2\" p:x=\"1\"/></r>");
    assertSingleError ("<r><?xmute mutator=\"attribute-order\"?><a x=\"1\"/></r>", "needs at least 2 attributes");
  }

  @Test
  public void testXmlAttributes ()
  {
    assertResults ("<r><?xmute mutator=\"xml-attributes\"?><a xml:lang=\"de\"/></r>",
                   "<r><a/></r>",
                   "<r><a xml:lang=\"de\" xml:space=\"preserve\"/></r>",
                   "<r><a xml:base=\"urn:xmlperm:base\" xml:lang=\"de\"/></r>",
                   "<r><a xml:id=\"xmlperm-id-1\" xml:lang=\"de\"/></r>");
  }

  @Test
  public void testNesting ()
  {
    assertResults ("<r xmlns:p=\"urn:p\"><?xmute mutator=\"nesting\" depths=\"1,3\" name=\"p:n\"?><a/><b/></r>",
                   "<r xmlns:p=\"urn:p\"><p:n><a/></p:n><b/></r>",
                   "<r xmlns:p=\"urn:p\"><p:n><p:n><p:n><a/></p:n></p:n></p:n><b/></r>");
    // The default depths, including 1000 levels
    final ICommonsList <String> aResults = XmlPermTestHelper.generate ("<r><?xmute mutator=\"nesting\"?><a/></r>");
    assertEquals (3, aResults.size ());
    assertEquals (1000, aResults.get (2).split ("<nest>", -1).length - 1);
    // The maximum depth can be cloned and written
    assertEquals (1, XmlPermTestHelper.generate ("<r><?xmute mutator=\"nesting\" depths=\"2000\"?><a/></r>").size ());
    assertSingleError ("<r><?xmute mutator=\"nesting\" depths=\"5000\"?><a/></r>", "larger than the maximum");
  }

  @Test
  public void testMove ()
  {
    // All positions for the middle element
    assertResults ("<r>\n  <a/>\n  <?xmute mutator=\"move\"?>\n  <b/>\n  <c/>\n</r>", BAC, ACB, BAC, ACB);
    // Only the applicable positions for the first element
    assertResults ("<r>\n  <?xmute mutator=\"move\"?>\n  <a/>\n  <b/>\n  <c/>\n</r>", BCA, BAC);
    assertResults ("<r>\n  <a/>\n  <b/>\n  <?xmute mutator=\"move\" position=\"first\"?>\n  <c/>\n</r>", CAB);
    // A comment directly before the element moves with it
    assertResults ("<r>\n  <a/>\n  <!-- about b -->\n  <?xmute mutator=\"move\" position=\"first\"?>\n  <b/>\n</r>",
                   "<r>\n  <!-- about b -->\n  <b/>\n  <a/>\n</r>");
    // Text between elements stays in place
    assertResults ("<r>A<a/>B<?xmute mutator=\"move\" position=\"after-next\"?><b/>C<c/>D</r>", "<r>A<a/>BC<c/><b/>D</r>");
    assertSingleError ("<r>\n  <?xmute mutator=\"move\" position=\"first\"?>\n  <a/>\n  <b/>\n</r>",
                       "does not change the position");
    assertSingleError ("<r><?xmute mutator=\"move\"?><a/></r>", "has no sibling elements");
  }

  @Test
  public void testReorderAll ()
  {
    // All permutations in lexicographic order without the original order
    assertResults ("<?xmute mutator=\"reorder\"?>\n" + ABC, ACB, BAC, BCA, CAB, CBA);
    assertResults ("<?xmute mutator=\"reorder\" mode=\"reverse\"?>\n" + ABC, CBA);
    // Nested element with comments
    assertResults ("<r><?xmute mutator=\"reorder\"?><p><!--1--><a/><!--2--><b/><!--end--></p></r>",
                   "<r><p><!--2--><b/><!--1--><a/><!--end--></p></r>");
  }

  @Test
  public void testReorderMax ()
  {
    final XmlPermAnalysis aAnalysis = XmlPermTestHelper.analyze ("<?xmute mutator=\"reorder\" max=\"2\"?>\n" + ABC,
                                                                 new XmlPermSettings ());
    assertEquals (2, aAnalysis.getTotalVariantCount ());
    final IError aWarning = aAnalysis.getErrorList ().getFirstOrNull ();
    assertTrue (aWarning.toString (), aWarning.getErrorText (null).contains ("Only the first 2 of 5 permutations"));
    assertResults ("<?xmute mutator=\"reorder\" max=\"2\"?>\n" + ABC, ACB, BAC);
  }

  @Test
  public void testReorderRandom ()
  {
    final String sXML = "<?xmute mutator=\"reorder\" mode=\"random\" count=\"4\"?>\n" +
                        "<r><a/><b/><c/><d/><e/></r>";
    final ICommonsList <String> aResults = XmlPermTestHelper.generate (sXML);
    assertEquals (4, aResults.size ());
    assertEquals (4, new CommonsHashSet <> (aResults).size ());
    assertTrue (!aResults.contains ("<r><a/><b/><c/><d/><e/></r>"));
    // Reproducible
    assertEquals (aResults, XmlPermTestHelper.generate (sXML));
    assertNotEquals (aResults, XmlPermTestHelper.generate (sXML, new XmlPermSettings ().setSeed (1)));

    // Asking for more than possible creates all
    assertEquals (5,
                  XmlPermTestHelper.generate ("<?xmute mutator=\"reorder\" mode=\"random\" count=\"50\"?>\n" + ABC)
                                   .size ());
  }

  @Test
  public void testReorderErrors ()
  {
    assertSingleError ("<?xmute mutator=\"reorder\"?><r>x<a/><b/></r>", "has mixed content");
    assertSingleError ("<?xmute mutator=\"reorder\"?><r><a/></r>", "less than 2 child elements");
    assertSingleError ("<?xmute mutator=\"reorder\" mode=\"all,reverse\"?><r><a/><b/></r>", "exactly one value");
  }
}
