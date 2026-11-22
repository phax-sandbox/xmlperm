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

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.xmlperm.cli.CliRunner.CliResult;

/**
 * Checks the files checked in under <code>examples/</code> with the command <code>check</code>, like the scripts
 * there do: the generated (covered) and the hand written declarations must still meet all their expectations.
 *
 * @author Philip Helger
 */
public final class ExamplesCheckTest
{
  private static final String BASIC1 = "../examples/basic1/";
  private static final String EN16931 = "../examples/en16931-ubl/";

  private static void _assertOK (final int nInputs, @NonNull final String... aArgs)
  {
    final CliResult aResult = CliRunner.run (aArgs);
    final String sOutput = aResult.out () + aResult.err ();
    assertEquals (sOutput, XmlPermCli.EXIT_OK, aResult.exitCode ());
    // Every input was analysed and meets its expectations
    assertEquals (sOutput, nInputs, sOutput.split ("meet their expectations", -1).length - 1);
  }

  @Test
  public void testBasic1 ()
  {
    // step4-check-all.sh
    _assertOK (2,
               "check",
               "--xsd",
               BASIC1 + "order.xsd",
               "--sch",
               BASIC1 + "order.sch",
               BASIC1 + "order-covered.xml",
               BASIC1 + "order-hand.xml");
  }

  @Test
  public void testEN16931 ()
  {
    // check.sh plus the hand annotated invoice of run.sh, with the settings of common.sh
    _assertOK (3,
               "check",
               "--xsd",
               EN16931 + "xsd/ubl21/maindoc/UBL-Invoice-2.1.xsd",
               "--xsd",
               EN16931 + "xsd/imported/CCTS_CCT_SchemaModule.xsd",
               "--xsd",
               EN16931 + "xsd/imported/xmldsig-core-schema.xsd",
               "--xsd",
               EN16931 + "xsd/imported/XAdES01903v132-201601.xsd",
               "--xsd",
               EN16931 + "xsd/imported/XAdES01903v141-201601.xsd",
               "--sch",
               EN16931 + "schematron/EN16931-UBL-validation-preprocessed.sch",
               "--sch-converter",
               "iso",
               EN16931 + "covered/example1-covered.xml",
               EN16931 + "covered/example2-bad-covered.xml",
               EN16931 + "ubl-tc434-example4-annotated.xml");
  }
}
