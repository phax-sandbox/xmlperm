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
package com.helger.xmlperm.core;

import static com.helger.xmlperm.core.XmlPermTestHelper.assertSingleError;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import org.junit.Test;
import org.w3c.dom.Node;
import org.w3c.dom.ProcessingInstruction;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.IXPathDocumentEvaluator;
import com.helger.xmlperm.core.mutator.EmptyMutator;
import com.helger.xmlperm.core.mutator.RemoveMutator;

/**
 * Test class for class {@link XmlPermEngine}.
 *
 * @author Philip Helger
 */
public final class XmlPermEngineTest
{
  @Test
  public void testDeclarationErrors ()
  {
    assertSingleError ("<r><?xmute mutator=\"remove?><a/></r>",
                       "Declaration 1: The value of key 'mutator' is not terminated");
    assertSingleError ("<r><?xmute mutator=\"klingon\"?><a/></r>", "Unknown mutator 'klingon'");
    assertSingleError ("<r><?xmute description=\"x\"?><a/></r>",
                       "The key 'mutator' with the name of the mutator is missing");
    assertSingleError ("<r><?xmute mutator=\"remove\" foo=\"bar\"?><a/></r>",
                       "The key 'foo' is not supported by mutator 'remove'");
    assertSingleError ("<r><?xmute mutator=\"remove\" id=\"1\" id=\"2\"?><a/></r>",
                       "The key 'id' may only be used once");
    assertSingleError ("<r><?xmute mutator=\"empty\" remove-attributes remove-attributes?><a/></r>",
                       "The key 'remove-attributes' may only be used once");
    assertSingleError ("<r><?xmute mutator=\"remove\" schema-valid=\"true\"?><a/></r>", "is a flag");
    assertSingleError ("<r><?xmute mutator=\"remove\" schema-valid schema-invalid?><a/></r>", "cannot be combined");
    assertSingleError ("<r><?xmute mutator=\"remove\" xpath?><a/></r>", "The key 'xpath' requires a value");
  }

  @Test
  public void testTargetErrors ()
  {
    assertSingleError ("<r><a/><?xmute mutator=\"remove\"?></r>", "not followed by a sibling element node");
    assertSingleError ("<r><?xmute mutator=\"remove\" node=\"comment\"?><a/></r>",
                       "not followed by a sibling comment node");
    assertSingleError ("<r><?xmute mutator=\"remove\" node=\"pi\"?><a/></r>", "Invalid value 'pi' of key 'node'");
    assertSingleError ("<r><?xmute mutator=\"remove\" node=\"text\" xpath=\"a\"?><a/></r>", "cannot be combined");
    assertSingleError ("<r><?xmute mutator=\"remove\" node=\"text\" attribute=\"x\"?>t</r>", "requires an element");
    assertSingleError ("<r><?xmute mutator=\"remove\" xpath=\"zz\"?><a/></r>", "does not select any node");
    assertSingleError ("<r><?xmute mutator=\"remove\" xpath=\"a[\"?><a/></r>",
                       "Failed to evaluate the XPath expression");
    assertSingleError ("<r><?xmute mutator=\"remove\" xpath=\"/\"?><a/></r>", "unsupported node");
    assertSingleError ("<r xmlns:p=\"urn:p\"><?xmute mutator=\"remove\" xpath=\"@xmlns:p\"?><a/></r>",
                       "does not select any node");
    assertSingleError ("<r><?xmute mutator=\"remove\" attribute=\"xmlns\"?><a/></r>", "Namespace declarations");
    assertSingleError ("<r><?xmute mutator=\"remove\" xpath=\"a/text()\" attribute=\"x\"?><a>t</a></r>",
                       "requires elements to be selected");
    // XPath with prefixes from the declaration scope
    assertTrue (XmlPermTestHelper.getErrors ("<r xmlns:p=\"urn:p\"><?xmute mutator=\"remove\" xpath=\"p:a\"?><p:a/></r>")
                                 .isEmpty ());
  }

  @Test
  public void testDocumentErrors ()
  {
    assertSingleError ("<r><a></r>", "");
    // No DOCTYPE allowed
    assertSingleError ("<!DOCTYPE r [<!ENTITY e 'v'>]><r>&e;</r>", "DOCTYPE");
    // No declaration is only a warning
    final XmlPermAnalysis aAnalysis = XmlPermTestHelper.analyze ("<r/>", new XmlPermSettings ());
    assertFalse (aAnalysis.hasErrors ());
    assertEquals (1, aAnalysis.getErrorList ().size ());
    assertEquals (0, aAnalysis.getTotalVariantCount ());
    assertTrue (XmlPermTestHelper.generate ("<r/>").isEmpty ());
  }

  @Test
  public void testAnalysis ()
  {
    final String sXML = "<?xml version=\"1.0\"?>\n" +
                        "<r>\n" +
                        "  <?xmlperm mutator=\"remove\" id=\"t1\" description=\"Remove a\"?>\n" +
                        "  <a/>\n" +
                        "  <?xmlperm mutator=\"values\"\n" +
                        "     values=\"1,2\"\n" +
                        "     attribute=\"x\"?>\n" +
                        "  <b x=\"0\"/>\n" +
                        "</r>";
    final XmlPermAnalysis aAnalysis = XmlPermTestHelper.analyze (sXML, new XmlPermSettings ());
    assertFalse (aAnalysis.hasErrors ());
    assertEquals ("test.xml", aAnalysis.getResourceID ());
    assertEquals (3, aAnalysis.getTotalVariantCount ());

    final ICommonsList <MutationDeclaration> aDecls = aAnalysis.getAllDeclarations ();
    assertEquals (2, aDecls.size ());

    final MutationDeclaration aDecl1 = aDecls.get (0);
    assertEquals (1, aDecl1.getIndex ());
    assertEquals (CXmlPerm.PI_TARGET_XMLPERM, aDecl1.getPiTarget ());
    assertEquals (3, aDecl1.getLineNumber ());
    assertEquals ("remove", aDecl1.getMutatorName ());
    assertEquals ("t1", aDecl1.getID ());
    assertEquals ("Remove a", aDecl1.getDescription ());
    assertTrue (aDecl1.getMutator () instanceof RemoveMutator);
    assertEquals (1, aDecl1.getVariantCount ());

    final MutationDeclaration aDecl2 = aDecls.get (1);
    assertEquals (2, aDecl2.getIndex ());
    assertEquals (CXmlPerm.PI_TARGET_XMLPERM, aDecl2.getPiTarget ());
    // A declaration spanning several lines is reported at its first line
    assertEquals (5, aDecl2.getLineNumber ());
    assertNull (aDecl2.getID ());
    assertEquals (2, aDecl2.getVariantCount ());

    // The declarations are removed from the analysed document
    assertEquals ("<r>\n  <a/>\n  <b x=\"0\"/>\n</r>",
                  XmlPermSerializer.getAsString (aAnalysis.getDocument ())
                                   .substring ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n".length ())
                                   .trim ());

    // Errors have the line number
    final XmlPermAnalysis aErrorAnalysis = XmlPermTestHelper.analyze ("<r>\n\n<?xmute mutator=\"x\"?><a/></r>",
                                                                      new XmlPermSettings ());
    assertEquals (3, aErrorAnalysis.getErrorList ().getFirstOrNull ().getErrorLocation ().getLineNumber ());
  }

  @Test
  public void testGenerateSingle ()
  {
    final String sXML = "<!-- top -->\n<?other x?>\n<r><?xmute mutator=\"remove\"?><a/><?xmute mutator=\"case\"?><b>x</b></r>";
    final XmlPermEngine aEngine = new XmlPermEngine ();
    final ICommonsList <MutationResult> aResults = aEngine.generateAll (sXML.getBytes (StandardCharsets.UTF_8), "in");
    assertEquals (3, aResults.size ());

    final ICommonsList <String> aNames = new CommonsArrayList <> ();
    for (final MutationResult aResult : aResults)
    {
      assertFalse (aResult.isCombined ());
      assertEquals (1, aResult.getAllAppliedMutations ().size ());
      aNames.add (aResult.getSuggestedFilename ("in"));
    }
    assertEquals (new CommonsArrayList <> ("in-1-1.xml", "in-2-1.xml", "in-2-2.xml"), aNames);
    assertEquals (1, aResults.get (0).getIndex ());
    assertEquals (3, aResults.get (2).getIndex ());
    assertEquals ("lower case", aResults.get (2).getAllAppliedMutations ().getFirstOrNull ().variantName ());
    assertEquals (2, aResults.get (2).getAllAppliedMutations ().getFirstOrNull ().variantIndex ());

    // Comments and other processing instructions outside the root are kept, each on its own line
    assertEquals ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<!-- top -->\n<?other x?>\n<r><b>x</b></r>\n",
                  new String (aResults.get (0).getAsBytes (), StandardCharsets.UTF_8));

    // Each result has its own document
    assertNotSame (aResults.get (0).getDocument (), aResults.get (1).getDocument ());
  }

  @Test
  public void testNestedDeclarations ()
  {
    // A declaration inside the target of another declaration
    XmlPermTestHelper.assertResults ("<r><?xmute mutator=\"remove\"?><a><?xmute mutator=\"empty\"?><b>x</b></a><c/></r>",
                                     "<r><c/></r>",
                                     "<r><a><b/></a><c/></r>");
    // Two declarations for the same target
    XmlPermTestHelper.assertResults ("<r><?xmute mutator=\"remove\"?><?xmute mutator=\"empty\"?><a>x</a></r>",
                                     "<r/>",
                                     "<r><a/></r>");
  }

  @Test
  public void testGenerateCombined ()
  {
    final String sXML = "<r><?xmute mutator=\"values\" values=\"1,2\"?><a/><?xmute mutator=\"remove\" xpath=\"b\"?><b/><b/></r>";
    final XmlPermSettings aSettings = new XmlPermSettings ().setCombine (true);
    assertEquals (new CommonsArrayList <> ("<r><a>1</a><b/></r>",
                                           "<r><a>1</a><b/></r>",
                                           "<r><a>2</a><b/></r>",
                                           "<r><a>2</a><b/></r>"), XmlPermTestHelper.generate (sXML, aSettings));

    final ICommonsList <MutationResult> aResults = new XmlPermEngine (aSettings).generateAll (sXML.getBytes (StandardCharsets.UTF_8),
                                                                                              null);
    assertEquals (4, aResults.size ());
    final MutationResult aLast = aResults.getLastOrNull ();
    assertTrue (aLast.isCombined ());
    assertEquals ("x-c4.xml", aLast.getSuggestedFilename ("x"));
    assertEquals (2, aLast.getAllAppliedMutations ().size ());
    assertEquals ("value '2'", aLast.getAllAppliedMutations ().get (0).variantName ());
    assertEquals (2, aLast.getAllAppliedMutations ().get (1).variantIndex ());

    // Mutations that change the structure do not affect the targets of other declarations
    assertEquals (new CommonsArrayList <> ("<r><b/></r>"),
                  XmlPermTestHelper.generate ("<r><?xmute mutator=\"remove\"?><a/><?xmute mutator=\"empty\"?><b>x</b></r>",
                                              aSettings));

    // Limit
    final XmlPermAnalysis aAnalysis = XmlPermTestHelper.analyze (sXML,
                                                                 new XmlPermSettings ().setCombine (true)
                                                                                       .setMaxCombinations (3));
    assertTrue (aAnalysis.hasErrors ());
    assertTrue (aAnalysis.getErrorList ()
                         .getFirstOrNull ()
                         .getErrorText (Locale.ROOT)
                         .contains ("more than 3 documents"));
  }

  @Test
  public void testReadmeExample ()
  {
    final String sXML = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                        "<Invoice xmlns:cbc=\"urn:cbc\">\n" +
                        "  <?xmute mutator=\"values\" values=\"EUR, USD, XXX\" attribute=\"currencyID\" description=\"Currencies\"?>\n" +
                        "  <cbc:Amount currencyID=\"EUR\">100.00</cbc:Amount>\n" +
                        "  <?xmute mutator=\"remove\" schema-invalid?>\n" +
                        "  <cbc:Note>Hello</cbc:Note>\n" +
                        "</Invoice>";
    XmlPermTestHelper.assertResults (sXML,
                                     "<Invoice xmlns:cbc=\"urn:cbc\">\n  <cbc:Amount currencyID=\"EUR\">100.00</cbc:Amount>\n  <cbc:Note>Hello</cbc:Note>\n</Invoice>",
                                     "<Invoice xmlns:cbc=\"urn:cbc\">\n  <cbc:Amount currencyID=\"USD\">100.00</cbc:Amount>\n  <cbc:Note>Hello</cbc:Note>\n</Invoice>",
                                     "<Invoice xmlns:cbc=\"urn:cbc\">\n  <cbc:Amount currencyID=\"XXX\">100.00</cbc:Amount>\n  <cbc:Note>Hello</cbc:Note>\n</Invoice>",
                                     "<Invoice xmlns:cbc=\"urn:cbc\">\n  <cbc:Amount currencyID=\"EUR\">100.00</cbc:Amount>\n</Invoice>");
  }

  @Test
  public void testVariants ()
  {
    final String sUpper = "<r>\n  <a>AB</a>\n</r>";
    final String sLower = "<r>\n  <a>ab</a>\n</r>";
    // All variants of the mutator
    XmlPermTestHelper.assertResults ("<r>\n  <?xmlperm mutator=\"case\"?>\n  <a>Ab</a>\n</r>", sUpper, sLower);
    // Only the selected ones, in the order of the mutator
    XmlPermTestHelper.assertResults ("<r>\n  <?xmlperm mutator=\"case\" variants=\"lower case\"?>\n  <a>Ab</a>\n</r>",
                                     sLower);
    XmlPermTestHelper.assertResults ("<r>\n  <?xmlperm mutator=\"case\" variants=\"lower case\" variants=\"upper case\"?>\n  <a>Ab</a>\n</r>",
                                     sUpper,
                                     sLower);
    // A name may contain commas
    XmlPermTestHelper.assertResults ("<r>\n  <?xmlperm mutator=\"values\" values=\"1|2,5\" separator=\"|\" variants=\"value '2,5'\"?>\n  <a>x</a>\n</r>",
                                     "<r>\n  <a>2,5</a>\n</r>");
    assertSingleError ("<r><?xmlperm mutator=\"case\" variants=\"other\"?><a>Ab</a></r>",
                       "The mutator creates no variant 'other' for element 'a'. Its variants are: 'upper case', 'lower case'");
    assertSingleError ("<r><?xmlperm mutator=\"case\" variants?><a>Ab</a></r>", "The key 'variants' requires a value");
  }

  @Test
  public void testRecompute ()
  {
    // Pairs in order: the second value sees the first recomputed value
    final String sChain = "<r>\n" +
                          "  <?xmlperm mutator=\"values\" values=\"5, 7\" recompute-xpath=\"sum\" recompute-value=\"l[1] + l[2]\" recompute-xpath=\"total\" recompute-value=\"sum * 2\"?>\n" +
                          "  <l>1</l>\n  <l>2</l>\n  <sum>3</sum>\n  <total>6</total>\n</r>";
    XmlPermTestHelper.assertResults (sChain,
                                     "<r>\n  <l>5</l>\n  <l>2</l>\n  <sum>7</sum>\n  <total>14</total>\n</r>",
                                     "<r>\n  <l>7</l>\n  <l>2</l>\n  <sum>9</sum>\n  <total>18</total>\n</r>");
    final ICommonsList <MutationResult> aResults = new XmlPermEngine ().generateAll (sChain.getBytes (StandardCharsets.UTF_8),
                                                                                     null);
    assertEquals (new CommonsArrayList <> ("sum = '7'", "total = '14'"),
                  aResults.get (0).getAllAppliedMutations ().get (0).recomputed ());
    // The variant name is not changed, so that 'variants' can select it
    assertEquals ("value '5'", aResults.get (0).getAllAppliedMutations ().get (0).variantName ());

    // An attribute, with the parent of the declaration as context
    XmlPermTestHelper.assertResults ("<r n=\"0\"><?xmlperm mutator=\"values\" values=\"3\" recompute-xpath=\"@n\" recompute-value=\"count(*) + a\"?><a>1</a></r>",
                                     "<r n=\"4\"><a>3</a></r>");
    // After a structural change
    XmlPermTestHelper.assertResults ("<r>\n  <?xmlperm mutator=\"remove\" recompute-xpath=\"sum\" recompute-value=\"sum(l)\"?>\n  <l>1</l>\n  <l>2</l>\n  <sum>3</sum>\n</r>",
                                     "<r>\n  <l>2</l>\n  <sum>2</sum>\n</r>");

    // Errors are found during the analysis
    // The keys always come as pairs: recompute-value directly after its recompute-xpath
    assertSingleError ("<r><?xmlperm mutator=\"remove\" recompute-xpath=\"sum\"?><l>1</l><sum>1</sum></r>",
                       "The key 'recompute-xpath' of pair 1 has no 'recompute-value'");
    assertSingleError ("<r><?xmlperm mutator=\"remove\" recompute-value=\"1\"?><l>1</l><sum>1</sum></r>",
                       "The key 'recompute-value' must follow directly after a 'recompute-xpath'");
    // Another key in between: the xpath has no value, and the value has no xpath
    assertEquals (new CommonsArrayList <> ("Declaration 1: The key 'recompute-xpath' of pair 1 must be followed directly by 'recompute-value', not by 'id'",
                                           "Declaration 1: The key 'recompute-value' must follow directly after a 'recompute-xpath'"),
                  XmlPermTestHelper.getErrors ("<r><?xmlperm mutator=\"remove\" recompute-xpath=\"sum\" id=\"x\" recompute-value=\"1\"?><l>1</l><sum>1</sum></r>"));
    // Equal counts are not enough: the second xpath comes before the first value
    final ICommonsList <String> aSwapped = XmlPermTestHelper.getErrors ("<r><?xmlperm mutator=\"remove\" recompute-xpath=\"sum\" recompute-xpath=\"sum\" recompute-value=\"1\" recompute-value=\"2\"?><l>1</l><sum>1</sum></r>");
    assertEquals (aSwapped.toString (), 2, aSwapped.size ());
    assertTrue (aSwapped.get (0),
                aSwapped.get (0)
                        .contains ("The key 'recompute-xpath' of pair 1 must be followed directly by 'recompute-value', not by 'recompute-xpath'"));
    assertTrue (aSwapped.get (1),
                aSwapped.get (1).contains ("The key 'recompute-value' must follow directly after a 'recompute-xpath'"));
    assertSingleError ("<r><?xmlperm mutator=\"remove\" recompute-xpath=\"sum\" recompute-value?><l>1</l><sum>1</sum></r>",
                       "The key 'recompute-value' requires a value");
    assertSingleError ("<r><?xmlperm mutator=\"remove\" recompute-xpath=\" \" recompute-value=\"1\"?><l>1</l><sum>1</sum></r>",
                       "The key 'recompute-xpath' requires a value");
    assertSingleError ("<r><?xmlperm mutator=\"values\" values=\"5\" recompute-xpath=\"nope\" recompute-value=\"1\"?><l>1</l></r>",
                       "Declaration 1: variant 1 'value '5'': The expression 'nope' of 'recompute-xpath' selects no node");
    assertSingleError ("<r><?xmlperm mutator=\"values\" values=\"5\" recompute-xpath=\".\" recompute-value=\"1\"?><l>1</l></r>",
                       "The element 'r' selected by '.' has child elements, so its value cannot be recomputed");
    assertSingleError ("<r><?xmlperm mutator=\"values\" values=\"5\" recompute-xpath=\"l\" recompute-value=\"(\"?><l>1</l></r>",
                       "Failed to evaluate the XPath expression '('");
  }

  @Test
  public void testNotation ()
  {
    final String sBody = "<r>\n  <?xmute mutator=\"remove\"?>\n  <a/>\n  <?xmlperm mutator=\"remove\"?>\n  <b/>\n</r>";
    // Only the selected target is processed, the other declarations stay in the document
    XmlPermTestHelper.assertResults ("<?xmlperm notation=\"xmute\"?>" + sBody,
                                     "<r>\n  <?xmlperm mutator=\"remove\"?>\n  <b/>\n</r>");
    XmlPermTestHelper.assertResults ("<!-- c -->\n<?xmute notation=\"XMLPERM\"?>\n" + sBody,
                                     "<!-- c -->\n<r>\n  <?xmute mutator=\"remove\"?>\n  <a/>\n</r>");

    // Without a notation declaration both targets must not be mixed
    assertSingleError (sBody, "The document uses both 'xmute' and 'xmlperm' declarations");

    final String sDecl = "<r><?xmute mutator=\"remove\"?><a/></r>";
    assertSingleError ("<r><?xmlperm notation=\"xmute\"?><?xmute mutator=\"remove\"?><a/></r>",
                       "must be placed before the root element");
    assertSingleError (sDecl + "<?xmlperm notation=\"xmute\"?>", "must be placed before the root element");
    assertSingleError ("<?xmlperm notation=\"xmute\"?><?xmlperm notation=\"xmute\"?>" + sDecl,
                       "Only one document declaration is allowed");
    assertSingleError ("<?xmlperm notation=\"xmute\" mutator=\"remove\"?>" + sDecl,
                       "may only contain the keys 'notation', 'seed', 'xpath-version' and 'generated-from', each once");
    assertSingleError ("<?xmlperm notation=\"xmute\" notation=\"xmute\"?>" + sDecl, "each once");
    assertSingleError ("<?xmlperm notation=\"foo\"?>" + sDecl,
                       "Invalid value 'foo' of key 'notation'. Allowed are 'xmute' and 'xmlperm'");
    // The information where the declarations come from has no effect and is not written
    XmlPermTestHelper.assertResults ("<?xmlperm generated-from=\"a.xsd, b.xsd\"?>\n" + sDecl, "<r/>");
    XmlPermTestHelper.assertResults ("<?xmlperm notation=\"xmute\" generated-from=\"a.xsd\"?>\n" + sBody,
                                     "<r>\n  <?xmlperm mutator=\"remove\"?>\n  <b/>\n</r>");
    assertSingleError ("<?xmlperm generated-from?>" + sDecl,
                       "The key 'generated-from' of the document declaration requires a value");
  }

  @Test
  public void testDocumentSeed ()
  {
    final String sBody = "<r><?xmute mutator=\"length\" lengths=\"20\"?><a>x</a></r>";
    final String sWithSeed = "<?xmlperm seed=\"4711\"?>" + sBody;

    // The document seed is used instead of the default seed
    final XmlPermAnalysis aAnalysis = XmlPermTestHelper.analyze (sWithSeed, new XmlPermSettings ());
    assertEquals (4711, aAnalysis.getSeed ());
    assertEquals (ESeedSource.DOCUMENT, aAnalysis.getSeedSource ());
    assertEquals (ESeedSource.PARAMETER,
                  XmlPermTestHelper.analyze (sWithSeed, new XmlPermSettings ().setSeed (0)).getSeedSource ());
    assertEquals (ESeedSource.DEFAULT, XmlPermTestHelper.analyze (sBody, new XmlPermSettings ()).getSeedSource ());
    assertNull (aAnalysis.getNotation ());
    assertEquals (XmlPermTestHelper.generate (sBody, new XmlPermSettings ().setSeed (4711)),
                  XmlPermTestHelper.generate (sWithSeed));
    assertNotEquals (XmlPermTestHelper.generate (sBody), XmlPermTestHelper.generate (sWithSeed));

    // An explicit seed overrides the document seed, also an explicit default
    assertEquals (0, XmlPermTestHelper.analyze (sWithSeed, new XmlPermSettings ().setSeed (0)).getSeed ());
    assertEquals (XmlPermTestHelper.generate (sBody),
                  XmlPermTestHelper.generate (sWithSeed, new XmlPermSettings ().setSeed (0)));
    assertEquals (0, XmlPermTestHelper.analyze (sBody, new XmlPermSettings ()).getSeed ());
    assertTrue (new XmlPermSettings ().setSeed (0).getClone ().isSeedExplicit ());
    assertFalse (new XmlPermSettings ().getClone ().isSeedExplicit ());

    // Both keys together
    final XmlPermAnalysis aBoth = XmlPermTestHelper.analyze ("<?xmlperm notation=\"xmute\" seed=\"-3\"?>" + sBody,
                                                             new XmlPermSettings ());
    assertFalse (aBoth.hasErrors ());
    assertEquals (-3, aBoth.getSeed ());
    assertEquals (CXmlPerm.PI_TARGET_XMUTE, aBoth.getNotation ());

    assertSingleError ("<?xmlperm seed=\"abc\"?>" + sBody, "Invalid value 'abc' of key 'seed'. An integer is required");
    assertSingleError ("<?xmlperm seed?>" + sBody, "The key 'seed' of the document declaration requires a value");
  }

  @Test
  public void testXPathVersion ()
  {
    final String sBody = "<r><?xmute mutator=\"remove\" xpath=\"b\"?><b/></r>";
    assertEquals (EXPathVersion.XPATH_10, XmlPermTestHelper.analyze (sBody, new XmlPermSettings ()).getXPathVersion ());
    assertEquals (EXPathVersion.XPATH_10,
                  XmlPermTestHelper.analyze ("<?xmlperm xpath-version=\"1.0\"?>" + sBody, new XmlPermSettings ())
                                   .getXPathVersion ());
    // XPath 3.1 needs an evaluator, which core does not have
    assertSingleError ("<?xmlperm xpath-version=\"3.1\"?>" + sBody, "no XPath 3.1 evaluator is registered");
    assertSingleError ("<?xmlperm xpath-version=\"2.0\"?>" + sBody,
                       "Invalid value '2.0' of key 'xpath-version'. Allowed are '1.0' and '3.1'");

    // A registered evaluator is used, and prepared only once per document
    final AtomicInteger aCalls = new AtomicInteger ();
    final XmlPermSettings aSettings = new XmlPermSettings ().setXPath31Evaluator (aDoc -> {
      aCalls.incrementAndGet ();
      return new IXPathDocumentEvaluator ()
      {
        public List <Node> selectNodes (final String sExpr,
                                        final Node aCtxNode,
                                        final ProcessingInstruction aDecl,
                                        final Map <String, String> aNS,
                                        final Consumer <String> aErr)
        {
          return List.of (aCtxNode.getLastChild ());
        }

        public String evaluateString (final String sExpr,
                                      final Node aCtxNode,
                                      final ProcessingInstruction aDecl,
                                      final Map <String, String> aNS,
                                      final Consumer <String> aErr)
        {
          return null;
        }
      };
    });
    final XmlPermAnalysis aAnalysis = XmlPermTestHelper.analyze ("<?xmlperm xpath-version=\"3.1\"?><r>" +
                                                                 "<?xmute mutator=\"remove\" xpath=\"x\"?>" +
                                                                 "<?xmute mutator=\"remove\" xpath=\"y\"?><a/><b/></r>",
                                                                 aSettings);
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    assertEquals (1, aCalls.get ());
    assertEquals ("element 'b'",
                  aAnalysis.getAllDeclarations ()
                           .get (1)
                           .getAllTargets ()
                           .getFirstOrNull ()
                           .getTarget ()
                           .getDisplayName ());
  }

  @Test
  public void testSchematronRuleIDs ()
  {
    final String sXML = "<r>" +
                        "<?xmute mutator=\"values\" values=\"x\" schematron-invalid=\" BR-1  BR-2 \" schematron-valid=\"BR-3\"?><a/>" +
                        "<?xmute mutator=\"values\" values=\"y\" schematron-valid=\"BR-1 BR-4\"?><b/>" +
                        "</r>";
    final XmlPermSettings aCombine = new XmlPermSettings ().setCombine (true);
    final XmlPermAnalysis aAnalysis = XmlPermTestHelper.analyze (sXML, aCombine);
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final MutationDeclaration aDecl = aAnalysis.getAllDeclarations ().getFirstOrNull ();
    // Split at any whitespace
    assertEquals ("[BR-1, BR-2]", aDecl.getSchematronInvalidRuleIDs ().toString ());
    assertEquals ("[BR-3]", aDecl.getSchematronValidRuleIDs ().toString ());

    final ICommonsList <MutationResult> aResults = new CommonsArrayList <> ();
    new XmlPermEngine (aCombine).generate (aAnalysis, aResults::add);
    assertEquals (1, aResults.size ());
    // Joined; BR-1 is expected to fire by the first declaration, so it is not expected to stay
    // silent
    assertEquals ("[BR-1, BR-2]", aResults.getFirstOrNull ().getSchematronRuleIDsToFire ().toString ());
    assertEquals ("[BR-3, BR-4]", aResults.getFirstOrNull ().getSchematronRuleIDsNotToFire ().toString ());
  }

  @Test
  public void testSchematronUnchanged ()
  {
    final String sXML = "<r>" +
                        "<?xmute mutator=\"char-ref\" schematron-unchanged?><a>x</a>" +
                        "<?xmute mutator=\"values\" values=\"y\" schematron-invalid=\"BR-1\"?><b/>" +
                        "</r>";
    XmlPermAnalysis aAnalysis = XmlPermTestHelper.analyze (sXML, new XmlPermSettings ());
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    assertTrue (aAnalysis.getAllDeclarations ().get (0).isSchematronUnchanged ());
    assertFalse (aAnalysis.getAllDeclarations ().get (1).isSchematronUnchanged ());

    ICommonsList <MutationResult> aResults = new CommonsArrayList <> ();
    new XmlPermEngine ().generate (aAnalysis, aResults::add);
    // The variants of char-ref, then the one of values
    assertTrue (aResults.size () > 2);
    for (final MutationResult aResult : aResults)
      assertTrue ((aResult != aResults.getLastOrNull ()) == aResult.isSchematronUnchanged ());

    // Combined with a mutation without the flag, it adds no expectation
    final XmlPermSettings aCombine = new XmlPermSettings ().setCombine (true);
    aAnalysis = XmlPermTestHelper.analyze (sXML, aCombine);
    aResults = new CommonsArrayList <> ();
    new XmlPermEngine (aCombine).generate (aAnalysis, aResults::add);
    assertTrue (aResults.isNotEmpty ());
    for (final MutationResult aResult : aResults)
    {
      assertFalse (aResult.isSchematronUnchanged ());
      assertEquals ("[BR-1]", aResult.getSchematronRuleIDsToFire ().toString ());
    }

    // A flag, once, not with the rule lists
    for (final String sPI : new String [] { "<?xmute mutator=\"char-ref\" schematron-unchanged=\"BR-1\"?>",
                                            "<?xmute mutator=\"char-ref\" schematron-unchanged schematron-unchanged?>",
                                            "<?xmute mutator=\"char-ref\" schematron-unchanged schematron-valid=\"BR-1\"?>",
                                            "<?xmute mutator=\"char-ref\" schematron-invalid=\"BR-1\" schematron-unchanged?>" })
      assertTrue (sPI, XmlPermTestHelper.analyze ("<r>" + sPI + "<a>x</a></r>", new XmlPermSettings ()).hasErrors ());
  }

  @Test
  public void testRegistry ()
  {
    final MutatorRegistry aRegistry = MutatorRegistry.getDefaultInstance ();
    assertEquals (40, aRegistry.getAllMutators ().size ());
    assertTrue (aRegistry.getMutatorOfName ("EMPTY") instanceof EmptyMutator);
    assertNotNull (aRegistry.getMutatorOfName ("noop"));
    assertNotNull (aRegistry.getMutatorOfName ("code"));
    assertNull (aRegistry.getMutatorOfName ("klingon"));
    assertNull (aRegistry.getMutatorOfName (null));
    // Sorted by name
    assertEquals ("alternative", aRegistry.getAllMutators ().getFirstOrNull ().getName ());
  }

  /**
   * Generate with default settings and return "expectation/source" per document, the source being
   * "d" for derived, "-" otherwise.
   */
  private static ICommonsList <String> _expectations (final String sXML, final XmlPermSettings aSettings)
  {
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    new XmlPermEngine (aSettings).generate (XmlPermTestHelper.analyze (sXML, aSettings),
                                            x -> ret.add (x.getSchemaExpectation ().getID () +
                                                          (x.isSchemaExpectationDerived () ? "/d" : "/-")));
    return ret;
  }

  @Test
  public void testDerivedSchemaExpectation ()
  {
    // Values beyond an inclusive limit and an exclusive limit itself are known invalid
    assertEquals (new CommonsArrayList <> ("unspecified/-", "invalid/d", "invalid/d", "unspecified/-"),
                  _expectations ("<r><?xmute mutator=\"number\" mode=\"boundary\" min-inclusive=\"0\" max-exclusive=\"10\"?><a>5</a></r>",
                                 new XmlPermSettings ()));
    // A declared expectation wins
    assertEquals (new CommonsArrayList <> ("valid/-", "valid/-", "valid/-", "valid/-"),
                  _expectations ("<r><?xmute mutator=\"number\" mode=\"boundary\" min-inclusive=\"0\" max-exclusive=\"10\" schema-valid?><a>5</a></r>",
                                 new XmlPermSettings ()));
    // A value created twice is known invalid if one of its variants is: "5" violates max-exclusive
    assertEquals (new CommonsArrayList <> ("invalid/d", "invalid/d"),
                  _expectations ("<r><?xmute mutator=\"number\" mode=\"boundary\" min-inclusive=\"5\" max-exclusive=\"5\"?><a>7</a></r>",
                                 new XmlPermSettings ()));
    // Lexically invalid values only with a stated type
    assertTrue (_expectations ("<r><?xmute mutator=\"number\" mode=\"invalid\"?><a>5</a></r>", new XmlPermSettings ())
                                                                                                                      .containsOnly ("unspecified/-"::equals));
    assertTrue (_expectations ("<r><?xmute mutator=\"number\" mode=\"invalid\" type=\"decimal\"?><a>5</a></r>",
                               new XmlPermSettings ()).containsOnly ("invalid/d"::equals));
    // Too many digits
    assertEquals (new CommonsArrayList <> ("unspecified/-", "invalid/d", "unspecified/-", "invalid/d"),
                  _expectations ("<r><?xmute mutator=\"number\" mode=\"precision\" total-digits=\"4\" fraction-digits=\"1\"?><a>5</a></r>",
                                 new XmlPermSettings ()));
    // Lengths outside the stated range
    assertEquals (new CommonsArrayList <> ("invalid/d", "unspecified/-", "unspecified/-", "invalid/d"),
                  _expectations ("<r><?xmute mutator=\"length\" min-length=\"2\" max-length=\"4\"?><a>x</a></r>",
                                 new XmlPermSettings ()));

    // Combine mode: a derived "invalid" makes the document invalid, a declared one is not derived
    final XmlPermSettings aCombine = new XmlPermSettings ().setCombine (true);
    assertEquals (new CommonsArrayList <> ("invalid/d", "unspecified/-"),
                  _expectations ("<r><?xmute mutator=\"length\" lengths=\"5\" max-length=\"4\"?><a>x</a>" +
                                 "<?xmute mutator=\"values\" values=\"y\" schema-valid?><b/></r>",
                                 aCombine));
    assertEquals (new CommonsArrayList <> ("invalid/-", "invalid/-"),
                  _expectations ("<r><?xmute mutator=\"length\" lengths=\"5\" max-length=\"4\"?><a>x</a>" +
                                 "<?xmute mutator=\"remove\" schema-invalid?><b/></r>",
                                 aCombine));
  }

  @Test
  public void testSchemaExpectation ()
  {
    final String sXML = "<r>" +
                        "<?xmute mutator=\"values\" values=\"x,y\" schema-valid?><a/>" +
                        "<?xmute mutator=\"remove\" schema-invalid?><b/>" +
                        "<?xmute mutator=\"identity\"?><c/>" +
                        "</r>";
    final XmlPermAnalysis aAnalysis = XmlPermTestHelper.analyze (sXML, new XmlPermSettings ());
    assertFalse (aAnalysis.hasErrors ());
    final ICommonsList <MutationDeclaration> aDecls = aAnalysis.getAllDeclarations ();
    assertEquals (EExpectedValidity.VALID, aDecls.get (0).getSchemaExpectation ());
    assertEquals (EExpectedValidity.INVALID, aDecls.get (1).getSchemaExpectation ());
    assertEquals (EExpectedValidity.UNSPECIFIED, aDecls.get (2).getSchemaExpectation ());
    assertEquals (4, aAnalysis.getTotalVariantCount ());
    assertEquals (2, aAnalysis.getCombinationCount ());

    // Single mode: the expectation of the one declaration
    final ICommonsList <EExpectedValidity> aExpected = new CommonsArrayList <> ();
    new XmlPermEngine ().generate (aAnalysis, x -> aExpected.add (x.getSchemaExpectation ()));
    assertEquals (new CommonsArrayList <> (EExpectedValidity.VALID,
                                           EExpectedValidity.VALID,
                                           EExpectedValidity.INVALID,
                                           EExpectedValidity.UNSPECIFIED), aExpected);

    // Combine mode: one "invalid" makes the document invalid
    aExpected.clear ();
    final XmlPermSettings aCombine = new XmlPermSettings ().setCombine (true);
    new XmlPermEngine (aCombine).generate (XmlPermTestHelper.analyze (sXML, aCombine),
                                           x -> aExpected.add (x.getSchemaExpectation ()));
    assertEquals (new CommonsArrayList <> (EExpectedValidity.INVALID, EExpectedValidity.INVALID), aExpected);

    // Combine mode: "valid" and unspecified is unspecified, all "valid" is valid
    aExpected.clear ();
    final String sXML2 = "<r>" +
                         "<?xmute mutator=\"values\" values=\"x\" schema-valid?><a/>" +
                         "<?xmute mutator=\"identity\"?><c/>" +
                         "</r>";
    new XmlPermEngine (aCombine).generate (XmlPermTestHelper.analyze (sXML2, aCombine),
                                           x -> aExpected.add (x.getSchemaExpectation ()));
    assertEquals (new CommonsArrayList <> (EExpectedValidity.UNSPECIFIED), aExpected);

    aExpected.clear ();
    final String sXML3 = "<r>" +
                         "<?xmute mutator=\"values\" values=\"x\" schema-valid?><a/>" +
                         "<?xmute mutator=\"identity\" schema-valid?><c/>" +
                         "</r>";
    new XmlPermEngine (aCombine).generate (XmlPermTestHelper.analyze (sXML3, aCombine),
                                           x -> aExpected.add (x.getSchemaExpectation ()));
    assertEquals (new CommonsArrayList <> (EExpectedValidity.VALID), aExpected);
  }
}
