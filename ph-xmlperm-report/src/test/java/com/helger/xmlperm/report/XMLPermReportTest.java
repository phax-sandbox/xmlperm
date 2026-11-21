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
package com.helger.xmlperm.report;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.json.IJsonArray;
import com.helger.json.IJsonObject;
import com.helger.phoxtrot.xpath.context.EXsdVersion;
import com.helger.phoxtrot.xsd.XsdSchema;
import com.helger.phoxtrot.xsd.XsdValidationResult;
import com.helger.xmlperm.core.EExpectedValidity;
import com.helger.xmlperm.core.XMLPermAnalysis;
import com.helger.xmlperm.core.XMLPermEngine;
import com.helger.xmlperm.core.XMLPermSettings;

/**
 * Test class for {@link XMLPermReport} and its writers.
 *
 * @author Philip Helger
 */
public final class XMLPermReportTest
{
  private static final String XML = "<?xmlperm seed=\"7\"?>\n" +
                                    "<r>\n" +
                                    "  <?xmute mutator=\"number\" mode=\"boundary\" max-inclusive=\"10\" id=\"n1\" description=\"Amount\"?>\n" +
                                    "  <a>5</a>\n" +
                                    "  <?xmute mutator=\"remove\" schema-valid?>\n" +
                                    "  <b/>\n" +
                                    "</r>";

  @NonNull
  private static XMLPermReport _createReport ()
  {
    final XMLPermSettings aSettings = new XMLPermSettings ();
    final XMLPermReport aReport = new XMLPermReport (XMLPermReport.Settings.of (aSettings,
                                                                                new XMLPermReport.Schema (new CommonsArrayList <> ("r.xsd"),
                                                                                                          "1.0")));
    final XMLPermEngine aEngine = new XMLPermEngine (aSettings);
    final XMLPermAnalysis aAnalysis = aEngine.analyze (XML.getBytes (StandardCharsets.UTF_8), "r.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final XMLPermReport.Input aInput = new XMLPermReport.Input ("in/r.xml", "r", aAnalysis);
    aInput.setBaseDocument (new XMLPermReport.XsdCheck (EExpectedValidity.VALID, "valid", true, new CommonsArrayList <> ()));
    aEngine.generate (aAnalysis, x -> {
      // Pretend a validation of the first document that does not meet its expectation
      final XMLPermReport.XsdCheck aCheck = x.getIndex () == 1 ? new XMLPermReport.XsdCheck (x.getSchemaExpectation (),
                                                                                             "invalid",
                                                                                             false,
                                                                                             new CommonsArrayList <> (new XMLPermReport.XsdError (Integer.valueOf (3),
                                                                                                                                                  null,
                                                                                                                                                  "cvc-x",
                                                                                                                                                  "Bad <value> & more",
                                                                                                                                                  "/r[1]/a[1]")))
                                                               : null;
      aInput.addDocument (XMLPermReport.Document.of (x, x.getSuggestedFilename ("r"), aCheck));
    });
    aReport.addInput (aInput);
    return aReport;
  }

  @Test
  public void testModel ()
  {
    final XMLPermReport aReport = _createReport ();
    assertNull (aReport.getSettings ().seed ());
    assertNull (aReport.getSettings ().maxCombinations ());
    assertTrue (aReport.getSettings ().mutators ().size () > 20);

    final XMLPermReport.Input aInput = aReport.getAllInputs ().getFirstOrNull ();
    assertEquals (7, aInput.getSeed ());
    assertEquals ("document", aInput.getSeedSource ().getID ());
    assertEquals (2, aInput.getAllDeclarations ().size ());
    // 2 boundary variants (only an upper limit: 10 and 11) and 1 removal
    assertEquals (3, aInput.getAllDocuments ().size ());

    final XMLPermReport.Summary aSummary = aReport.getSummary ();
    assertEquals (new XMLPermReport.Summary (1, 0, 3, 1), aSummary);
  }

  @Test
  public void testJson ()
  {
    final IJsonObject aJson = XMLPermReportJsonWriter.getAsJson (_createReport ());
    assertNotNull (aJson.getAsString ("xmlperm"));
    final IJsonObject aSettings = aJson.getAsObject ("settings");
    assertFalse (aSettings.containsKey ("seed"));
    assertEquals ("1.0", aSettings.getAsString ("xsdVersion"));

    final IJsonObject aInput = aJson.getAsArray ("inputs").getObjectAtIndex (0);
    assertEquals (7, aInput.getAsInt ("seed"));
    assertEquals ("document", aInput.getAsString ("seedSource"));
    final IJsonObject aDecl = aInput.getAsArray ("declarations").getObjectAtIndex (0);
    assertEquals ("n1", aDecl.getAsString ("id"));
    assertEquals (3, aDecl.getAsInt ("line"));

    final IJsonArray aDocs = aInput.getAsArray ("documents");
    assertEquals (3, aDocs.size ());
    // "10" is within the limit, "11" beyond it, the removal is declared valid
    assertEquals ("unspecified", aDocs.getObjectAtIndex (0).getAsString ("schemaExpectation"));
    assertFalse (aDocs.getObjectAtIndex (0).containsKey ("schemaExpectationSource"));
    assertEquals ("derived", aDocs.getObjectAtIndex (1).getAsString ("schemaExpectationSource"));
    assertTrue (aDocs.getObjectAtIndex (1).getAsArray ("mutations").getObjectAtIndex (0).getAsBoolean ("knownInvalid"));
    assertEquals ("declared", aDocs.getObjectAtIndex (2).getAsString ("schemaExpectationSource"));
    assertEquals ("cvc-x",
                  aDocs.getObjectAtIndex (0).getAsObject ("xsd").getAsArray ("errors").getObjectAtIndex (0).getAsString ("code"));

    assertEquals (1, aJson.getAsObject ("summary").getAsInt ("expectationsNotMet"));
    assertTrue (XMLPermReportJsonWriter.getAsString (_createReport (), null).endsWith ("}\n"));
  }

  @Test
  public void testXmlIsValid () throws IOException
  {
    final String sXml = XMLPermReportXmlWriter.getAsString (_createReport (), null);
    assertTrue (sXml, sXml.contains ("xmlns=\"" + CXMLPermReport.NAMESPACE_URI + "\""));
    assertTrue (sXml, sXml.contains ("seedSource=\"document\""));
    assertTrue (sXml, sXml.contains ("schemaExpectationSource=\"derived\""));
    assertTrue (sXml, sXml.contains ("Bad &lt;value&gt; &amp; more"));

    final XsdSchema aSchema = XsdSchema.compileFiles (List.of (Path.of ("src/main/resources/" + CXMLPermReport.XSD_PATH)),
                                                      EXsdVersion.V10,
                                                      null);
    final XsdValidationResult aResult = aSchema.validateText (sXml);
    assertTrue (aResult.errors ().toString () + "\n" + sXml, aResult.valid ());
  }
}
