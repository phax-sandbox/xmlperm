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
package com.helger.xmlperm.xsd;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.junit.BeforeClass;
import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.phoxtrot.xpath.context.EXsdVersion;
import com.helger.xmlperm.core.EExpectedValidity;
import com.helger.xmlperm.core.MutationResult;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermEngine;
import com.helger.xmlperm.core.XmlPermSettings;

/**
 * Test class for class {@link XmlPermXsdValidator}.
 *
 * @author Philip Helger
 */
public final class XmlPermXsdValidatorTest
{
  private static final Path XSD = Path.of ("src/test/resources/external/simple.xsd");
  private static final Path XML = Path.of ("src/test/resources/external/simple.xml");

  private static XmlPermXsdValidator s_aValidator;

  @BeforeClass
  public static void beforeClass () throws Exception
  {
    s_aValidator = XmlPermXsdValidator.createFromFiles (List.of (XSD), EXsdVersion.V10);
  }

  @Test
  public void testSingleMode () throws Exception
  {
    final XmlPermEngine aEngine = new XmlPermEngine ();
    final XmlPermAnalysis aAnalysis = aEngine.analyze (XML);
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());

    final XsdCheckResult aBase = s_aValidator.checkBaseDocument (aAnalysis);
    assertEquals (aBase.errors ().toString (), EXsdVerdict.VALID, aBase.verdict ());
    assertTrue (aBase.isExpectationMet ());

    final ICommonsList <XsdCheckResult> aChecks = new CommonsArrayList <> ();
    final ICommonsList <MutationResult> aResults = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      aResults.add (x);
      aChecks.add (s_aValidator.check (x));
    });
    assertEquals (5, aChecks.size ());

    // EUR, USD
    assertEquals (EExpectedValidity.VALID, aChecks.get (0).expected ());
    assertEquals (EXsdVerdict.VALID, aChecks.get (0).verdict ());
    assertTrue (aChecks.get (0).isExpectationMet ());
    assertEquals (EXsdVerdict.VALID, aChecks.get (1).verdict ());
    assertTrue (aChecks.get (1).isExpectationMet ());

    // XXX
    assertEquals (EExpectedValidity.INVALID, aChecks.get (2).expected ());
    assertEquals (EXsdVerdict.INVALID, aChecks.get (2).verdict ());
    assertTrue (aChecks.get (2).isExpectationMet ());
    assertFalse (aChecks.get (2).errors ().isEmpty ());

    // "abc" is not a decimal, but declared as valid
    assertEquals (EExpectedValidity.VALID, aChecks.get (3).expected ());
    assertEquals (EXsdVerdict.INVALID, aChecks.get (3).verdict ());
    assertFalse (aChecks.get (3).isExpectationMet ());

    // Note removed
    assertEquals ("simple-4-1.xml", aResults.get (4).getSuggestedFilename ("simple"));
    assertEquals (EXsdVerdict.VALID, aChecks.get (4).verdict ());
    assertTrue (aChecks.get (4).isExpectationMet ());
  }

  @Test
  public void testCombineMode () throws Exception
  {
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setCombine (true));
    final XmlPermAnalysis aAnalysis = aEngine.analyze (XML);
    assertFalse (aAnalysis.hasErrors ());
    assertEquals (2, aAnalysis.getCombinationCount ());

    final ICommonsList <XsdCheckResult> aChecks = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> aChecks.add (s_aValidator.check (x)));
    assertEquals (2, aChecks.size ());
    for (final XsdCheckResult aCheck : aChecks)
    {
      // One declaration expects invalid
      assertEquals (EExpectedValidity.INVALID, aCheck.expected ());
      assertEquals (EXsdVerdict.INVALID, aCheck.verdict ());
      assertTrue (aCheck.isExpectationMet ());
    }
  }

  @Test
  public void testUnspecified ()
  {
    final XsdCheckResult aCheck = s_aValidator.check ("<Doc xmlns='urn:test'/>", EExpectedValidity.UNSPECIFIED);
    assertEquals (EXsdVerdict.INVALID, aCheck.verdict ());
    assertTrue (aCheck.isExpectationMet ());
  }
}
