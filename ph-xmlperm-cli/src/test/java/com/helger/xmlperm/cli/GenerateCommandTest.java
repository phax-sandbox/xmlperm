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

/**
 * Test class for class {@link GenerateCommand}.
 *
 * @author Philip Helger
 */
public final class GenerateCommandTest
{
  private static final String SIMPLE_XML = "src/test/resources/external/simple.xml";
  private static final String SIMPLE_XSD = "src/test/resources/external/simple.xsd";

  @Rule
  public final TemporaryFolder m_aTempFolder = new TemporaryFolder ();

  @Test
  public void testGenerate () throws Exception
  {
    final File aDir = new File (m_aTempFolder.getRoot (), "out");
    final CliResult aResult = CliRunner.run ("generate", "-o", aDir.getPath (), SIMPLE_XML);
    assertEquals (aResult.err (), XMLPermCli.EXIT_OK, aResult.exitCode ());
    assertTrue (aResult.out ().contains ("Wrote 5 document(s)"));

    for (final String sName : new String [] { "simple-1-1.xml",
                                              "simple-1-2.xml",
                                              "simple-2-1.xml",
                                              "simple-3-1.xml",
                                              "simple-4-1.xml",
                                              ManifestHelper.MANIFEST_FILENAME })
      assertTrue (sName, new File (aDir, sName).isFile ());
    assertEquals ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                  "<Doc xmlns=\"urn:test\">\n" +
                  "  <ID>1</ID>\n" +
                  "  <Amount currencyID=\"USD\">100.00</Amount>\n" +
                  "  <Note>Hello</Note>\n" +
                  "</Doc>\n",
                  Files.readString (new File (aDir, "simple-1-2.xml").toPath (), StandardCharsets.UTF_8));

    final IJsonObject aManifest = JsonReader.builder ()
                                            .source (new File (aDir, ManifestHelper.MANIFEST_FILENAME))
                                            .readAsObject ();
    assertNotNull (aManifest);
    final IJsonObject aInput = aManifest.getAsArray ("inputs").getObjectAtIndex (0);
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
    assertEquals (XMLPermCli.EXIT_FAILURE, aResult.exitCode ());
    assertEquals ("", aResult.out ());

    final IJsonObject aManifest = JsonReader.builder ()
                                            .source (new File (aDir, ManifestHelper.MANIFEST_FILENAME))
                                            .readAsObject ();
    final IJsonObject aInput = aManifest.getAsArray ("inputs").getObjectAtIndex (0);
    assertEquals ("valid", aInput.getAsObject ("baseDocument").getAsObject ("xsd").getAsString ("verdict"));
    final IJsonObject aXsd = aInput.getAsArray ("documents").getObjectAtIndex (3).getAsObject ("xsd");
    assertEquals ("valid", aXsd.getAsString ("expected"));
    assertEquals ("invalid", aXsd.getAsString ("verdict"));
    assertFalse (aXsd.getAsBoolean ("expectationMet"));
    assertEquals ("cvc-datatype-valid", aXsd.getAsArray ("errors").getObjectAtIndex (0).getAsString ("code"));
  }

  @Test
  public void testGenerateCombineWithoutManifest () throws Exception
  {
    final File aDir = m_aTempFolder.newFolder ();
    final CliResult aResult = CliRunner.run ("generate", "--combine", "--no-manifest", "-o", aDir.getPath (), SIMPLE_XML);
    assertEquals (aResult.err (), XMLPermCli.EXIT_OK, aResult.exitCode ());
    assertTrue (new File (aDir, "simple-c1.xml").isFile ());
    assertTrue (new File (aDir, "simple-c2.xml").isFile ());
    assertFalse (new File (aDir, ManifestHelper.MANIFEST_FILENAME).exists ());
  }

  @Test
  public void testUsageErrors ()
  {
    // Missing output directory
    assertEquals (XMLPermCli.EXIT_USAGE, CliRunner.run ("generate", SIMPLE_XML).exitCode ());

    // Same base name
    final CliResult aResult = CliRunner.run ("generate",
                                             "-o",
                                             m_aTempFolder.getRoot ().getPath (),
                                             SIMPLE_XML,
                                             "src/test/resources/external/other/simple.xml");
    assertEquals (XMLPermCli.EXIT_USAGE, aResult.exitCode ());
    assertTrue (aResult.err (), aResult.err ().contains ("same base name"));
  }
}
