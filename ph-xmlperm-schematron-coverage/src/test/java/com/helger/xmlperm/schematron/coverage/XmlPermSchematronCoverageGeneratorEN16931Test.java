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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.io.resource.FileSystemResource;
import com.helger.phoxtrot.xpath.context.EXsdVersion;
import com.helger.schematron.model.PSSchema;
import com.helger.schematron.sch.SchematronResourceSCH;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermEngine;
import com.helger.xmlperm.core.XmlPermSerializer;
import com.helger.xmlperm.core.XmlPermSettings;
import com.helger.xmlperm.schematron.SchematronCheckResult;
import com.helger.xmlperm.schematron.XmlPermSchematronValidator;
import com.helger.xmlperm.xsd.EXsdVerdict;
import com.helger.xmlperm.xsd.XmlPermXPath31Evaluator;
import com.helger.xmlperm.xsd.XmlPermXsdTypeSource;
import com.helger.xmlperm.xsd.XmlPermXsdValidator;
import com.helger.xmlperm.xsd.XsdCheckResult;

/**
 * Runs the Schematron coverage on the EN 16931 UBL example of the project (folder
 * <code>examples/en16931-ubl</code>) and checks every claim of the result.
 *
 * @author Philip Helger
 */
public final class XmlPermSchematronCoverageGeneratorEN16931Test
{
  private static final Logger LOGGER = LoggerFactory.getLogger (XmlPermSchematronCoverageGeneratorEN16931Test.class);
  private static final Path BASE = Path.of ("../examples/en16931-ubl");

  @Test
  public void testEN16931 () throws Exception
  {
    final ICommonsList <Path> aXsds = new CommonsArrayList <> (BASE.resolve ("xsd/ubl21/maindoc/UBL-Invoice-2.1.xsd"),
                                                              BASE.resolve ("xsd/imported/CCTS_CCT_SchemaModule.xsd"),
                                                              BASE.resolve ("xsd/imported/xmldsig-core-schema.xsd"),
                                                              BASE.resolve ("xsd/imported/XAdES01903v132-201601.xsd"),
                                                              BASE.resolve ("xsd/imported/XAdES01903v141-201601.xsd"));
    final File aSch = BASE.resolve ("schematron/EN16931-UBL-validation-preprocessed.sch").toFile ();
    final ICommonsList <String> aErrors = new CommonsArrayList <> ();
    final PSSchema aRules = XmlPermSchematronRules.read (new FileSystemResource (aSch), aErrors::add);
    assertNotNull (aErrors.toString (), aRules);
    final XmlPermXsdValidator aXsd = XmlPermXsdValidator.createFromFiles (aXsds, EXsdVersion.V10);
    final XmlPermSchematronValidator aSchValidator = new XmlPermSchematronValidator (List.of (SchematronResourceSCH.builderFromFile (aSch)
                                                                                                                       .build ()));
    final XmlPermSchematronCoverageResult aResult = new XmlPermSchematronCoverageGenerator (aXsd.getSchema (),
                                                                                           List.of ("UBL-Invoice-2.1.xsd"),
                                                                                           List.of (aRules),
                                                                                           aSchValidator).generate (Files.readAllBytes (BASE.resolve ("xml/example1.xml")),
                                                                                                                    "example1.xml");
    assertNotNull (aResult.errors ().toString (), aResult.document ());
    for (final ESchematronCoverageStatus e : ESchematronCoverageStatus.values ())
      LOGGER.info (e + ": " + aResult.getCount (e));
    // Every claim the analysis derives is confirmed by the Schematron
    assertEquals (0, aResult.getCount (ESchematronCoverageStatus.NOT_CONFIRMED));
    // Including the absence rules UBL-CR-* (the missing content built from the XML Schema)
    assertTrue (aResult.getCount (ESchematronCoverageStatus.COVERED) >= 700);

    // Every expectation of the result is met
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aXsd.getSchema ()))
                                                                           .setXPath31Evaluator (new XmlPermXPath31Evaluator ()));
    final XmlPermAnalysis aAnalysis = aEngine.analyze (XmlPermSerializer.getAsBytes (aResult.document ()), "covered.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsList <String> aNotMet = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final XsdCheckResult aCheck = aXsd.check (x);
      if (!aCheck.isExpectationMet ())
        aNotMet.add (x.getSuggestedFilename ("covered") + ": " + aCheck);
      if (aCheck.verdict () != EXsdVerdict.INVALID)
      {
        final SchematronCheckResult aSchCheck = aSchValidator.check (x, x.getAsBytes ());
        if (!aSchCheck.isExpectationMet ())
          aNotMet.add (x.getSuggestedFilename ("covered") + ": " + aSchCheck);
      }
    });
    assertTrue (aNotMet.toString (), aNotMet.isEmpty ());
  }
}
