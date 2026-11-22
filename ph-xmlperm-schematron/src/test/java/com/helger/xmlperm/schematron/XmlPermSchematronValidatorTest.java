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
package com.helger.xmlperm.schematron;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;

import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.schematron.ISchematronResource;
import com.helger.schematron.schxslt2.xslt.SchematronResourceSchXslt2;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermEngine;

/**
 * Test class for class {@link XmlPermSchematronValidator}.
 *
 * @author Philip Helger
 */
public final class XmlPermSchematronValidatorTest
{
  @Test
  public void testExpectations ()
  {
    final ISchematronResource aSch = SchematronResourceSchXslt2.builderFromFile ("src/test/resources/external/invoice.sch").build ();
    assertTrue (aSch.isValidSchematron ());
    final XmlPermSchematronValidator aValidator = new XmlPermSchematronValidator (new CommonsArrayList <> (aSch));

    final XmlPermEngine aEngine = new XmlPermEngine ();
    final XmlPermAnalysis aAnalysis = aEngine.analyze (("<Invoice>" +
                                                        "<?xmute mutator=\"remove\" schematron-invalid=\"BR-01\"?><ID>1</ID>" +
                                                        "<?xmute mutator=\"values\" values=\"5,-1\" schematron-valid=\"BR-01\"?><Amount>10</Amount>" +
                                                        "<?xmute mutator=\"insert\" xml=\"<Note/>\" schematron-invalid=\"INFO-01\" schematron-valid=\"BR-01 BR-02\"?><X/>" +
                                                        "<?xmute mutator=\"values\" values=\"-2\" xpath=\"Amount\" schematron-valid=\"BR-02\"?>" +
                                                        "</Invoice>").getBytes (StandardCharsets.UTF_8),
                                                       "invoice.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());

    // The base document fires nothing
    assertTrue (aValidator.checkBaseDocument (aAnalysis).fired ().isEmpty ());

    final ICommonsList <String> aResults = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final SchematronCheckResult aCheck = aValidator.check (x, x.getAsBytes ());
      assertNull (aCheck.error ());
      aResults.add (x.getAllAppliedMutations ().getFirstOrNull ().variantName () +
                    " fired=" +
                    aCheck.getFiredRuleIDs () +
                    " met=" +
                    aCheck.isExpectationMet ());
    });
    assertEquals (new CommonsArrayList <> ("remove fired=[BR-01] met=true",
                                           "value '5' fired=[] met=true",
                                           // BR-02 fires, but only BR-01 must not
                                           "value '-1' fired=[BR-02] met=true",
                                           "insert after '<Note/>' fired=[INFO-01] met=true",
                                           // Wrongly declared: BR-02 fires
                                           "value '-2' fired=[BR-02] met=false"),
                  aResults);
  }

  @Test
  public void testUnchanged ()
  {
    final ISchematronResource aSch = SchematronResourceSchXslt2.builderFromFile ("src/test/resources/external/invoice.sch").build ();
    final XmlPermSchematronValidator aValidator = new XmlPermSchematronValidator (new CommonsArrayList <> (aSch));

    final XmlPermEngine aEngine = new XmlPermEngine ();
    // The base document fires BR-02
    final XmlPermAnalysis aAnalysis = aEngine.analyze (("<Invoice><ID>1</ID>" +
                                                        "<?xmute mutator=\"char-ref\" schematron-unchanged?><Amount>-1</Amount>" +
                                                        "<?xmute mutator=\"values\" values=\"5\" xpath=\"Amount\" schematron-unchanged?>" +
                                                        "<?xmute mutator=\"insert\" xml=\"<Note/>\" schematron-unchanged?><X/>" +
                                                        "<?xmute mutator=\"remove\" xpath=\"ID\" schematron-unchanged?>" +
                                                        "</Invoice>").getBytes (StandardCharsets.UTF_8),
                                                       "invoice.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final SchematronCheckResult aBase = aValidator.checkBaseDocument (aAnalysis);
    assertEquals ("[BR-02]", aBase.getFiredRuleIDs ().toString ());

    final ICommonsList <String> aResults = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final SchematronCheckResult aCheck = aValidator.check (x, x.getAsBytes (), aBase);
      assertNull (aCheck.error ());
      assertTrue (aCheck.unchanged ());
      assertTrue (aCheck.hasExpectation ());
      aResults.add (x.getAllAppliedMutations ().getFirstOrNull ().variantName () +
                    " missing=" +
                    aCheck.getMissingRuleIDs () +
                    " unexpected=" +
                    aCheck.getUnexpectedRuleIDs () +
                    " met=" +
                    aCheck.isExpectationMet ());
    });
    // Only the character references keep the result
    assertEquals (new CommonsArrayList <> ("decimal missing=[] unexpected=[] met=true",
                                           "hex missing=[] unexpected=[] met=true",
                                           "value '5' missing=[BR-02] unexpected=[] met=false",
                                           "insert after '<Note/>' missing=[] unexpected=[INFO-01] met=false",
                                           "remove missing=[] unexpected=[BR-01] met=false"),
                  aResults);

    // Without the check of the base document
    aEngine.generate (aAnalysis, x -> {
      try
      {
        aValidator.check (x, x.getAsBytes ());
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
    });

    // The base document could not be checked
    final SchematronCheckResult aBroken = new SchematronCheckResult (aBase.toFire (),
                                                                     aBase.notToFire (),
                                                                     false,
                                                                     aBase.fired (),
                                                                     "broken");
    aEngine.generate (aAnalysis, x -> assertFalse (aValidator.check (x, x.getAsBytes (), aBroken).isExpectationMet ()));
  }
}
