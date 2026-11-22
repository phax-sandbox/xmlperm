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
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.helger.base.array.ArrayHelper;
import com.helger.xmlperm.cli.CliRunner.CliResult;

/**
 * Test class for class {@link CheckCommand}.
 *
 * @author Philip Helger
 */
public final class CheckCommandTest
{
  private static final String SIMPLE_XML = "src/test/resources/external/simple.xml";
  private static final String SIMPLE_XSD = "src/test/resources/external/simple.xsd";

  /** The folder of the reports */
  @Rule
  public final TemporaryFolder m_aTempFolder = new TemporaryFolder ();

  @Test
  public void testCheck ()
  {
    // Without -v only the summary per input, not every declaration
    CliResult aResult = CliRunner.run ("check", SIMPLE_XML);
    assertEquals (aResult.err (), XmlPermCli.EXIT_OK, aResult.exitCode ());
    assertTrue (aResult.out ().contains ("4 declaration(s), 5 document(s)"));
    assertFalse (aResult.out () + aResult.err (), (aResult.out () + aResult.err ()).contains ("Declaration 1 (line"));

    aResult = CliRunner.run ("check", "-v", SIMPLE_XML);
    assertEquals (aResult.err (), XmlPermCli.EXIT_OK, aResult.exitCode ());
    // Debug messages go to stderr
    assertTrue (aResult.err (),
                aResult.err ()
                       .contains ("[debug]   Declaration 1 (line 4, mutator 'values'): 2 variants, schema valid"));
    assertTrue (aResult.err ()
                       .contains ("[debug]   Declaration 2 (line 5, mutator 'values'): 1 variant, schema invalid"));
  }

  @Test
  public void testCheckCombine ()
  {
    final CliResult aResult = CliRunner.run ("check", "--combine", SIMPLE_XML);
    assertEquals (aResult.err (), XmlPermCli.EXIT_OK, aResult.exitCode ());
    assertTrue (aResult.out ().contains ("4 declaration(s), 2 document(s)"));

    assertEquals (XmlPermCli.EXIT_FAILURE,
                  CliRunner.run ("check", "--combine", "--max-combinations", "1", SIMPLE_XML).exitCode ());
    assertEquals (XmlPermCli.EXIT_USAGE, CliRunner.run ("check", "--max-combinations", "0", SIMPLE_XML).exitCode ());
  }

  @Test
  public void testCheckXsd ()
  {
    final CliResult aResult = CliRunner.run ("check", "--xsd", SIMPLE_XSD, SIMPLE_XML);
    assertEquals (XmlPermCli.EXIT_FAILURE, aResult.exitCode ());
    assertTrue (aResult.err (),
                aResult.err ().contains ("'simple-3-1.xml' is expected to be valid, but it is invalid"));
    assertTrue (aResult.err (), aResult.err ().contains ("cvc-datatype-valid"));
    assertTrue (aResult.err (), aResult.err ().contains ("1 of 5 document(s)"));

    // XSD 1.1 gives the same results
    assertEquals (XmlPermCli.EXIT_FAILURE,
                  CliRunner.run ("check", "--xsd", SIMPLE_XSD, "--xsd-version", "1.1", SIMPLE_XML).exitCode ());
  }

  @Test
  public void testCheckReport ()
  {
    final File aDir = new File (m_aTempFolder.getRoot (), "report");
    // Without --report-dir nothing is written
    assertEquals (XmlPermCli.EXIT_OK, CliRunner.run ("check", SIMPLE_XML).exitCode ());
    assertFalse (aDir.exists ());

    final CliResult aResult = CliRunner.run ("check",
                                             "--report-dir",
                                             aDir.getPath (),
                                             "--report-format",
                                             "both",
                                             SIMPLE_XML);
    assertEquals (aResult.err (), XmlPermCli.EXIT_OK, aResult.exitCode ());
    assertTrue (new File (aDir, "xmlperm-report.json").isFile ());
    assertTrue (new File (aDir, "xmlperm-report.xml").isFile ());
    // Only the report, no documents
    assertEquals (2, aDir.list ().length);

    assertEquals (XmlPermCli.EXIT_USAGE,
                  CliRunner.run ("check", "--report-dir", aDir.getPath (), "--report-format", "csv", SIMPLE_XML)
                           .exitCode ());
  }

  @Test
  public void testCheckSchematronOnlyForSchemaValid ()
  {
    final String sSch = "src/test/resources/external/schematron-xsd.sch";
    // Schema-invalid documents are not checked against the Schematron
    CliResult aResult = CliRunner.run ("check",
                                       "--xsd",
                                       SIMPLE_XSD,
                                       "--sch",
                                       sSch,
                                       "src/test/resources/external/schematron-xsd-skipped.xml");
    assertEquals (aResult.out () + aResult.err (), XmlPermCli.EXIT_OK, aResult.exitCode ());

    // A Schematron that cannot be applied to a schema-valid document fails it, also without
    // expectations
    aResult = CliRunner.run ("check",
                             "--xsd",
                             SIMPLE_XSD,
                             "--sch",
                             sSch,
                             "src/test/resources/external/schematron-xsd-error.xml");
    assertEquals (XmlPermCli.EXIT_FAILURE, aResult.exitCode ());
    assertTrue (aResult.err (), aResult.err ().contains ("could not be applied"));
    assertTrue (aResult.err (), aResult.err ().contains ("1 of 1 document(s)"));
  }

  @Test
  public void testCheckSchematronUnchanged ()
  {
    final CliResult aResult = CliRunner.run ("check",
                                             "--sch",
                                             "src/test/resources/external/schematron.sch",
                                             "src/test/resources/external/schematron-unchanged.xml");
    assertEquals (XmlPermCli.EXIT_FAILURE, aResult.exitCode ());
    // The character references keep the result, the value 0 does not
    assertTrue (aResult.err (),
                aResult.err ()
                       .contains ("'schematron-unchanged-2-1.xml' is expected to fire only the Schematron rules of the document without mutations, but [DOC-02] fired as well"));
    assertTrue (aResult.err (), aResult.err ().contains ("1 of 3 document(s)"));
  }

  @Test
  public void testCheckThreads () throws IOException
  {
    // The output and the report do not depend on the number of threads
    final String [] aInputs = { "--xsd",
                                SIMPLE_XSD,
                                "--sch",
                                "src/test/resources/external/schematron.sch",
                                SIMPLE_XML,
                                "src/test/resources/external/schematron-unchanged.xml" };
    String sReport = null;
    CliResult aFirst = null;
    for (final String sThreads : new String [] { "1", "4" })
    {
      final File aDir = new File (m_aTempFolder.getRoot (), "threads" + sThreads);
      final CliResult aResult = CliRunner.run (ArrayHelper.getConcatenated (new String [] { "check",
                                                                                         "--threads",
                                                                                         sThreads,
                                                                                         "--report-dir",
                                                                                         aDir.getPath () },
                                                                            aInputs));
      assertEquals (XmlPermCli.EXIT_FAILURE, aResult.exitCode ());
      final String sThisReport = Files.readString (new File (aDir, "xmlperm-report.json").toPath ());
      if (aFirst == null)
      {
        aFirst = aResult;
        sReport = sThisReport;
      }
      else
      {
        assertEquals (aFirst.out (), aResult.out ().replace ("threads4", "threads1"));
        assertEquals (aFirst.err (), aResult.err ());
        assertEquals (sReport, sThisReport);
      }
    }

    assertEquals (XmlPermCli.EXIT_USAGE, CliRunner.run ("check", "--threads", "0", SIMPLE_XML).exitCode ());
  }

  @Test
  public void testErrors ()
  {
    // Errors in the declarations
    CliResult aResult = CliRunner.run ("check", "src/test/resources/external/broken.xml");
    assertEquals (XmlPermCli.EXIT_FAILURE, aResult.exitCode ());
    assertTrue (aResult.err (), aResult.err ().contains ("does-not-exist"));
    assertTrue (aResult.err (), aResult.err ().contains ("has errors"));

    // Invalid XML Schema
    aResult = CliRunner.run ("check", "--xsd", "src/test/resources/external/invalid.xsd", SIMPLE_XML);
    assertEquals (XmlPermCli.EXIT_ERROR, aResult.exitCode ());
    assertTrue (aResult.err (), aResult.err ().contains ("The XML Schema cannot be used"));

    // Usage errors
    assertEquals (XmlPermCli.EXIT_USAGE, CliRunner.run ("check", "does-not-exist.xml").exitCode ());
    assertEquals (XmlPermCli.EXIT_USAGE,
                  CliRunner.run ("check", "--xsd", "does-not-exist.xsd", SIMPLE_XML).exitCode ());
    assertEquals (XmlPermCli.EXIT_USAGE,
                  CliRunner.run ("check", "--xsd", SIMPLE_XSD, "--xsd-version", "2.0", SIMPLE_XML).exitCode ());
    assertEquals (XmlPermCli.EXIT_USAGE, CliRunner.run ("check").exitCode ());
  }
}
