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
package com.helger.xmlperm.cli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.helger.json.IJsonArray;
import com.helger.json.IJsonObject;
import com.helger.json.serialize.JsonReader;
import com.helger.xmlperm.cli.CliRunner.CliResult;
import com.helger.xmlperm.report.CXmlPermReport;

/**
 * Test class for class {@link GenerateCommand}.
 *
 * @author Philip Helger
 */
public final class GenerateCommandTest
{
  private static final String SIMPLE_XML = "src/test/resources/external/simple.xml";
  private static final String SIMPLE_XSD = "src/test/resources/external/simple.xsd";
  private static final String SCHEMATRON_XML = "src/test/resources/external/schematron.xml";
  private static final String SCHEMATRON_SCH = "src/test/resources/external/schematron.sch";

  @Rule
  public final TemporaryFolder m_aTempFolder = new TemporaryFolder ();

  @Test
  public void testGenerate () throws Exception
  {
    final File aDir = new File (m_aTempFolder.getRoot (), "out");
    final CliResult aResult = CliRunner.run ("generate", "-o", aDir.getPath (), SIMPLE_XML);
    assertEquals (aResult.err (), XmlPermCli.EXIT_OK, aResult.exitCode ());
    assertTrue (aResult.out ().contains ("Wrote 5 document(s)"));

    for (final String sName : new String [] { "simple-1-1.xml",
                                              "simple-1-2.xml",
                                              "simple-2-1.xml",
                                              "simple-3-1.xml",
                                              "simple-4-1.xml",
                                              CXmlPermReport.DEFAULT_FILENAME_JSON })
      assertTrue (sName, new File (aDir, sName).isFile ());
    assertEquals ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                  "<Doc xmlns=\"urn:test\">\n" +
                  "  <ID>1</ID>\n" +
                  "  <Amount currencyID=\"USD\">100.00</Amount>\n" +
                  "  <Note>Hello</Note>\n" +
                  "</Doc>\n",
                  Files.readString (new File (aDir, "simple-1-2.xml").toPath (), StandardCharsets.UTF_8));

    final IJsonObject aReport = JsonReader.builder ()
                                            .source (new File (aDir, CXmlPermReport.DEFAULT_FILENAME_JSON))
                                            .readAsObject ();
    assertNotNull (aReport);
    final IJsonObject aInput = aReport.getAsArray ("inputs").getObjectAtIndex (0);
    assertEquals (4, aInput.getAsArray ("declarations").size ());
    final IJsonArray aDocs = aInput.getAsArray ("documents");
    assertEquals (5, aDocs.size ());
    final IJsonObject aDoc = aDocs.getObjectAtIndex (1);
    assertEquals ("simple-1-2.xml", aDoc.getAsString ("file"));
    assertEquals ("valid", aDoc.getAsString ("schemaExpectation"));
    assertFalse (aDoc.containsKey ("xsd"));
  }

  @Test
  public void testGenerateXsd () throws Exception
  {
    final File aDir = m_aTempFolder.newFolder ();
    final CliResult aResult = CliRunner.run ("generate", "-q", "-o", aDir.getPath (), "--xsd", SIMPLE_XSD, SIMPLE_XML);
    assertEquals (XmlPermCli.EXIT_FAILURE, aResult.exitCode ());
    assertEquals ("", aResult.out ());

    final IJsonObject aReport = JsonReader.builder ()
                                            .source (new File (aDir, CXmlPermReport.DEFAULT_FILENAME_JSON))
                                            .readAsObject ();
    final IJsonObject aInput = aReport.getAsArray ("inputs").getObjectAtIndex (0);
    assertEquals ("valid", aInput.getAsObject ("baseDocument").getAsObject ("xsd").getAsString ("verdict"));
    final IJsonObject aXsd = aInput.getAsArray ("documents").getObjectAtIndex (3).getAsObject ("xsd");
    assertEquals ("valid", aXsd.getAsString ("expected"));
    assertEquals ("invalid", aXsd.getAsString ("verdict"));
    assertFalse (aXsd.getAsBoolean ("expectationMet"));
    assertEquals ("cvc-datatype-valid", aXsd.getAsArray ("errors").getObjectAtIndex (0).getAsString ("code"));
  }

  @Test
  public void testGenerateCombineWithoutReport () throws Exception
  {
    final File aDir = m_aTempFolder.newFolder ();
    final CliResult aResult = CliRunner.run ("generate", "--combine", "--no-report", "-o", aDir.getPath (), SIMPLE_XML);
    assertEquals (aResult.err (), XmlPermCli.EXIT_OK, aResult.exitCode ());
    assertTrue (new File (aDir, "simple-c1.xml").isFile ());
    assertTrue (new File (aDir, "simple-c2.xml").isFile ());
    assertFalse (new File (aDir, CXmlPermReport.DEFAULT_FILENAME_JSON).exists ());
  }

  @Test
  public void testGenerateXmlReport () throws Exception
  {
    final File aDir = m_aTempFolder.newFolder ();
    final CliResult aResult = CliRunner.run ("generate", "-q", "--report-format", "both", "-o", aDir.getPath (), SIMPLE_XML);
    assertEquals (aResult.err (), XmlPermCli.EXIT_OK, aResult.exitCode ());
    assertTrue (new File (aDir, CXmlPermReport.DEFAULT_FILENAME_JSON).isFile ());
    final String sXml = Files.readString (new File (aDir, CXmlPermReport.DEFAULT_FILENAME_XML).toPath (),
                                          StandardCharsets.UTF_8);
    assertTrue (sXml, sXml.contains ("<report xmlns=\"" + CXmlPermReport.NAMESPACE_URI + "\""));
    assertTrue (sXml, sXml.contains ("<summary inputs=\"1\" failedInputs=\"0\" documents=\"5\" expectationsNotMet=\"0\""));

    final File aDir2 = m_aTempFolder.newFolder ();
    assertEquals (XmlPermCli.EXIT_OK,
                  CliRunner.run ("generate", "-q", "--report-format", "xml", "-o", aDir2.getPath (), SIMPLE_XML).exitCode ());
    assertFalse (new File (aDir2, CXmlPermReport.DEFAULT_FILENAME_JSON).exists ());
    assertTrue (new File (aDir2, CXmlPermReport.DEFAULT_FILENAME_XML).isFile ());

    assertEquals (XmlPermCli.EXIT_USAGE,
                  CliRunner.run ("generate", "--report-format", "yaml", "-o", aDir2.getPath (), SIMPLE_XML).exitCode ());
  }

  @Test
  public void testGenerateSchematron () throws Exception
  {
    for (final String sConverter : new String [] { "schxslt2", "iso" })
    {
      final File aDir = m_aTempFolder.newFolder ();
      final CliResult aResult = CliRunner.run ("generate",
                                               "-q",
                                               "-o",
                                               aDir.getPath (),
                                               "--sch",
                                               SCHEMATRON_SCH,
                                               "--sch-converter",
                                               sConverter,
                                               SCHEMATRON_XML);
      // The wrongly declared expectation fails
      assertEquals (sConverter + ": " + aResult.err (), XmlPermCli.EXIT_FAILURE, aResult.exitCode ());

      final IJsonObject aReport = JsonReader.builder ()
                                            .source (new File (aDir, CXmlPermReport.DEFAULT_FILENAME_JSON))
                                            .readAsObject ();
      assertEquals (sConverter, aReport.getAsObject ("settings").getAsObject ("schematron").getAsString ("converter"));
      final IJsonArray aDocs = aReport.getAsArray ("inputs").getObjectAtIndex (0).getAsArray ("documents");
      assertEquals (4, aDocs.size ());
      final IJsonObject aRemoved = aDocs.getObjectAtIndex (0).getAsObject ("schematron");
      assertEquals ("DOC-01", aRemoved.getAsArray ("toFire").getAsString (0));
      assertEquals ("DOC-01", aRemoved.getAsArray ("fired").getObjectAtIndex (0).getAsString ("id"));
      assertTrue (aRemoved.getAsBoolean ("expectationMet"));
      // Amount 0 fires DOC-02, which is not part of the expectation
      assertTrue (aDocs.getObjectAtIndex (2).getAsObject ("schematron").getAsBoolean ("expectationMet"));
      assertFalse (aDocs.getObjectAtIndex (3).getAsObject ("schematron").getAsBoolean ("expectationMet"));
      assertEquals (1, aReport.getAsObject ("summary").getAsInt ("expectationsNotMet"));
    }
    assertEquals (XmlPermCli.EXIT_USAGE,
                  CliRunner.run ("check", "--sch", SCHEMATRON_SCH, "--sch-converter", "magic", SCHEMATRON_XML).exitCode ());
    assertEquals (XmlPermCli.EXIT_USAGE, CliRunner.run ("check", "--sch", "missing.sch", SCHEMATRON_XML).exitCode ());
  }

  @Test
  public void testUsageErrors ()
  {
    // Missing output directory
    assertEquals (XmlPermCli.EXIT_USAGE, CliRunner.run ("generate", SIMPLE_XML).exitCode ());

    // Same base name
    final CliResult aResult = CliRunner.run ("generate",
                                             "-o",
                                             m_aTempFolder.getRoot ().getPath (),
                                             SIMPLE_XML,
                                             "src/test/resources/external/other/simple.xml");
    assertEquals (XmlPermCli.EXIT_USAGE, aResult.exitCode ());
    assertTrue (aResult.err (), aResult.err ().contains ("same base name"));
  }
}
