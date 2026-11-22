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
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.helger.xmlperm.cli.CliRunner.CliResult;

/**
 * Test class for class {@link CoverageCommand}.
 *
 * @author Philip Helger
 */
public final class CoverageCommandTest
{
  private static final String PLAIN_XML = "src/test/resources/external/plain.xml";
  private static final String SIMPLE_XSD = "src/test/resources/external/simple.xsd";

  @Rule
  public final TemporaryFolder m_aTempFolder = new TemporaryFolder ();

  @Test
  public void testCoverageThenCheck () throws Exception
  {
    final File aOut = new File (m_aTempFolder.getRoot (), "covered.xml");
    final CliResult aResult = CliRunner.run ("coverage", "--xsd", SIMPLE_XSD, "-o", aOut.getPath (), PLAIN_XML);
    assertEquals (aResult.err (), XmlPermCli.EXIT_OK, aResult.exitCode ());
    final String sCovered = Files.readString (aOut.toPath (), StandardCharsets.UTF_8);
    assertTrue (sCovered, sCovered.contains ("<?xmlperm generated-from=\"simple.xsd\"?>"));
    assertTrue (sCovered, sCovered.contains ("<?xmlperm mutator=\"number\" type=\"decimal\" description=\"schema type decimal (xs:decimal)\" id=\"coverage-"));
    assertTrue (sCovered, sCovered.contains ("<?xmlperm mutator=\"enumeration\" attribute=\"currencyID\" codes=\"EUR, USD\""));
    assertTrue (sCovered, sCovered.contains ("<?xmlperm mutator=\"remove\" attribute=\"currencyID\" schema-invalid"));

    // Every expectation of the covered document is met
    final CliResult aCheck = CliRunner.run ("check", "--xsd", SIMPLE_XSD, aOut.getPath ());
    assertEquals (aCheck.out () + aCheck.err (), XmlPermCli.EXIT_OK, aCheck.exitCode ());
    // The declarations state the schema, so they also work without it
    final CliResult aCheckWithout = CliRunner.run ("check", aOut.getPath ());
    assertEquals (aCheckWithout.out () + aCheckWithout.err (), XmlPermCli.EXIT_OK, aCheckWithout.exitCode ());

    assertEquals (XmlPermCli.EXIT_USAGE, CliRunner.run ("coverage", "-o", aOut.getPath (), PLAIN_XML).exitCode ());
  }

  @Test
  public void testCoverageSchematron () throws Exception
  {
    final String sSch = "src/test/resources/external/coverage.sch";
    final File aOut = new File (m_aTempFolder.getRoot (), "covered-sch.xml");
    final CliResult aResult = CliRunner.run ("coverage",
                                             "--xsd",
                                             SIMPLE_XSD,
                                             "--sch",
                                             sSch,
                                             "--sch-converter",
                                             "iso",
                                             "-o",
                                             aOut.getPath (),
                                             PLAIN_XML);
    assertEquals (aResult.err (), XmlPermCli.EXIT_OK, aResult.exitCode ());
    assertTrue (aResult.out (), aResult.out ().contains ("Schematron coverage of 3 rule(s): covered 2,"));
    assertTrue (aResult.out (), aResult.out ().contains ("unsupported 1,"));
    final String sCovered = Files.readString (aOut.toPath (), StandardCharsets.UTF_8);
    // The removal of the optional note is a variant of the XML Schema coverage
    assertTrue (sCovered, sCovered.contains ("variants=\"count 0\" schematron-invalid=\"DOC-01\""));
    assertTrue (sCovered, sCovered.contains ("<?xmlperm mutator=\"values\" values=\"-1\" schematron-invalid=\"DOC-02\""));

    // Every expectation of the covered document is met
    final CliResult aCheck = CliRunner.run ("check", "--xsd", SIMPLE_XSD, "--sch", sSch, "--sch-converter", "iso", aOut.getPath ());
    assertEquals (aCheck.out () + aCheck.err (), XmlPermCli.EXIT_OK, aCheck.exitCode ());

    // The rules are analysed, so precompiled XSLT cannot be used
    assertEquals (XmlPermCli.EXIT_USAGE,
                  CliRunner.run ("coverage", "--xsd", SIMPLE_XSD, "--sch-xslt", sSch, "-o", aOut.getPath (), PLAIN_XML).exitCode ());
  }
}
