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
package com.helger.xmlperm.schematron.coverage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsSet;
import com.helger.io.resource.FileSystemResource;
import com.helger.phoxtrot.xpath.context.EXsdVersion;
import com.helger.schematron.model.PSSchema;
import com.helger.schematron.sch.SchematronResourceSCH;
import com.helger.xmlperm.core.EExpectedValidity;
import com.helger.xmlperm.schematron.XmlPermSchematronValidator;
import com.helger.xmlperm.xsd.EXsdVerdict;
import com.helger.xmlperm.xsd.XmlPermXsdValidator;

/**
 * Test class for class {@link XmlPermSchematronMutantGenerator}.
 *
 * @author Philip Helger
 */
public final class XmlPermSchematronMutantGeneratorTest
{
  private static final Path BASE = Path.of ("src/test/resources/external");

  @Test
  public void testDoc () throws Exception
  {
    final File aSch = BASE.resolve ("doc.sch").toFile ();
    final ICommonsList <String> aErrors = new CommonsArrayList <> ();
    final PSSchema aRules = XmlPermSchematronRules.read (new FileSystemResource (aSch), aErrors::add);
    assertNotNull (aErrors.toString (), aRules);
    final XmlPermXsdValidator aXsd = XmlPermXsdValidator.createFromFiles (List.of (BASE.resolve ("doc.xsd")), EXsdVersion.V10);
    final XmlPermSchematronValidator aSchValidator = new XmlPermSchematronValidator (List.of (SchematronResourceSCH.builderFromFile (aSch)
                                                                                                                       .build ()));
    final XmlPermSchematronMutantGenerator aGenerator = new XmlPermSchematronMutantGenerator (aXsd.getSchema (),
                                                                                             List.of ("doc.xsd"),
                                                                                             List.of (aRules),
                                                                                             aSchValidator);
    final byte [] aXml = Files.readAllBytes (BASE.resolve ("doc.xml"));
    final XmlPermMutantsResult aAll = aGenerator.generate (aXml, "some/dir/doc.xml");
    assertFalse (aAll.errors ().toString (), aAll.errors ().containsAtLeastOneError ());
    assertTrue (aAll.failingCount () > 0);
    assertEquals (aAll.failingCount () + aAll.otherCount (), aAll.mutants ().size ());

    final ICommonsSet <String> aNames = new CommonsHashSet <> ();
    boolean bFailingPart = true;
    for (final XmlPermMutant aMutant : aAll.mutants ())
    {
      assertTrue (aMutant.filename (), aMutant.filename ().startsWith ("doc"));
      assertTrue (aMutant.filename (), aNames.add (aMutant.filename ()));
      // Failing mutants first
      if (!aMutant.isFailing ())
        bFailingPart = false;
      else
        assertTrue (bFailingPart);
      assertEquals (EXsdVerdict.VALID, aXsd.check (new String (aMutant.bytes (), StandardCharsets.UTF_8),
                                                   EExpectedValidity.VALID)
                                           .verdict ());
      // The claimed rules really fire
      if (aMutant.isFailing ())
        assertTrue (aMutant.filename (),
                    aSchValidator.check (aMutant.bytes (), aMutant.schematronRuleIDsToFire (), Set.of ()).isExpectationMet ());
    }

    // The maximum takes the failing ones first
    final XmlPermMutantsResult aOne = aGenerator.setMaxMutants (1).generate (aXml, "doc.xml");
    assertEquals (1, aOne.mutants ().size ());
    assertTrue (aOne.mutants ().getFirstOrNull ().isFailing ());
    // Only a part is kept in memory, but all are counted
    assertEquals (aAll.failingCount (), aOne.failingCount ());
    assertEquals (aAll.otherCount (), aOne.otherCount ());
    assertTrue (aNames.contains (aOne.mutants ().getFirstOrNull ().filename ()));

    // Thinned more than once, still spread over the instance and taken from all mutants
    final int nMax = 2;
    assertTrue (Integer.toString (aAll.otherCount ()), aAll.otherCount () > 4 * nMax);
    final XmlPermMutantsResult aOther = aGenerator.setMaxMutants (aAll.failingCount () + nMax).generate (aXml, "doc.xml");
    assertEquals (aAll.failingCount () + nMax, aOther.mutants ().size ());
    final ICommonsList <XmlPermMutant> aOtherMutants = aOther.mutants ().getAll (x -> !x.isFailing ());
    assertEquals (nMax, aOtherMutants.size ());
    for (final XmlPermMutant aMutant : aOtherMutants)
      assertTrue (aMutant.filename (), aNames.contains (aMutant.filename ()));
    // The first one is the first of all, the second one from the second half
    final ICommonsList <XmlPermMutant> aAllOther = aAll.mutants ().getAll (x -> !x.isFailing ());
    assertEquals (aAllOther.getFirstOrNull ().filename (), aOtherMutants.getFirstOrNull ().filename ());
    final String sLast = aOtherMutants.getLastOrNull ().filename ();
    assertTrue (sLast, aAllOther.findFirstIndex (x -> x.filename ().equals (sLast)) >= aAllOther.size () / 2 - 1);
  }
}
