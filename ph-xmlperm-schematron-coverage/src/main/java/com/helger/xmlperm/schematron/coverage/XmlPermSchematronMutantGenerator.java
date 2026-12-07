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

import java.util.List;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.string.StringHelper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsSet;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.phoxtrot.xsd.XsdSchema;
import com.helger.schematron.model.PSSchema;
import com.helger.xmlperm.core.EExpectedValidity;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermEngine;
import com.helger.xmlperm.core.XmlPermSerializer;
import com.helger.xmlperm.core.XmlPermSettings;
import com.helger.xmlperm.schematron.XmlPermSchematronValidator;
import com.helger.xmlperm.xsd.EXsdVerdict;
import com.helger.xmlperm.xsd.XmlPermXPath31Evaluator;
import com.helger.xmlperm.xsd.XmlPermXsdTypeSource;
import com.helger.xmlperm.xsd.XmlPermXsdValidator;

/**
 * Creates schema-valid mutants of a positive instance in one step: runs the
 * {@link XmlPermSchematronCoverageGenerator}, generates all documents of the covered instance and
 * keeps the schema-valid ones (a Schematron expects schema-valid input). Mutants that make
 * Schematron rules fire come first, one per distinct set of rule IDs; then the mutants that only
 * change values within their schema types. With a maximum, the mutants of each group are taken
 * evenly spread over the instance, failing ones first.
 * <p>
 * Meant for tools that need failing variants of a corpus without the declarations, e.g. to check
 * that a changed Schematron still gives the same results on the failure paths.
 *
 * @author Philip Helger
 */
public final class XmlPermSchematronMutantGenerator
{
  /** The default maximum number of mutants per instance: no limit */
  public static final int DEFAULT_MAX_MUTANTS = Integer.MAX_VALUE;
  /** The base name of the suggested file names if the resource ID has none */
  public static final String DEFAULT_BASE_NAME = "mutant";

  private final XsdSchema m_aSchema;
  private final XmlPermSchematronCoverageGenerator m_aCoverageGenerator;
  private int m_nMaxMutants = DEFAULT_MAX_MUTANTS;

  /**
   * Constructor
   *
   * @param aSchema
   *        The compiled XML Schema, compiled with the documentation kept. May not be
   *        <code>null</code>.
   * @param aSchemaNames
   *        The names of the schema files for the <code>generated-from</code> key. May not be
   *        <code>null</code>.
   * @param aRules
   *        The preprocessed Schematrons (see {@link XmlPermSchematronRules}). May neither be
   *        <code>null</code> nor empty.
   * @param aSchValidator
   *        The validator with the same Schematrons, used to confirm the claims. May not be
   *        <code>null</code>.
   */
  public XmlPermSchematronMutantGenerator (@NonNull final XsdSchema aSchema,
                                           @NonNull final List <String> aSchemaNames,
                                           @NonNull final List <PSSchema> aRules,
                                           @NonNull final XmlPermSchematronValidator aSchValidator)
  {
    m_aCoverageGenerator = new XmlPermSchematronCoverageGenerator (aSchema, aSchemaNames, aRules, aSchValidator);
    m_aSchema = aSchema;
  }

  /**
   * @return The maximum number of mutants per instance. Default {@link #DEFAULT_MAX_MUTANTS}.
   */
  public int getMaxMutants ()
  {
    return m_nMaxMutants;
  }

  /**
   * @param nMaxMutants
   *        The maximum number of mutants per instance, &gt; 0.
   * @return this for chaining
   */
  @NonNull
  public XmlPermSchematronMutantGenerator setMaxMutants (final int nMaxMutants)
  {
    ValueEnforcer.isGT0 (nMaxMutants, "MaxMutants");
    m_nMaxMutants = nMaxMutants;
    return this;
  }

  /**
   * Take up to <code>nMax</code> entries, evenly spread over the list.
   */
  @NonNull
  private static ICommonsList <XmlPermMutant> _getSpread (@NonNull final ICommonsList <XmlPermMutant> aList, final int nMax)
  {
    if (aList.size () <= nMax)
      return aList.getClone ();
    final ICommonsList <XmlPermMutant> ret = new CommonsArrayList <> ();
    for (int i = 0; i < nMax; ++i)
      ret.add (aList.get ((int) ((long) i * aList.size () / nMax)));
    return ret;
  }

  /**
   * Create the mutants of an instance.
   *
   * @param aXml
   *        The instance. It should be valid against the schema and the Schematron. May not be
   *        <code>null</code>.
   * @param sResourceID
   *        An ID of the instance for error locations; its file name without extension is the base
   *        of the suggested file names. May be <code>null</code>.
   * @return The result. Never <code>null</code>.
   */
  @NonNull
  public XmlPermMutantsResult generate (final byte @NonNull [] aXml, @Nullable final String sResourceID)
  {
    ValueEnforcer.notNull (aXml, "Xml");
    final ErrorList aErrors = new ErrorList ();
    final XmlPermSchematronCoverageResult aCoverage = m_aCoverageGenerator.generate (aXml, sResourceID);
    aErrors.addAll (aCoverage.errors ());
    if (aCoverage.document () == null)
      return new XmlPermMutantsResult (new CommonsArrayList <> (), 0, 0, aErrors);

    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (m_aSchema))
                                                                           .setXPath31Evaluator (new XmlPermXPath31Evaluator ()));
    final XmlPermAnalysis aAnalysis = aEngine.analyze (XmlPermSerializer.getAsBytes (aCoverage.document ()), sResourceID);
    if (aAnalysis.hasErrors ())
    {
      aErrors.addAll (aAnalysis.getErrorList ());
      return new XmlPermMutantsResult (new CommonsArrayList <> (), 0, 0, aErrors);
    }

    String sBaseName = sResourceID == null ? "" : sResourceID.replaceFirst ("^.*[/\\\\]", "").replaceFirst ("\\.[^.]*$", "");
    if (StringHelper.isEmpty (sBaseName))
      sBaseName = DEFAULT_BASE_NAME;
    final String sFinalBaseName = sBaseName;

    // Kept as bytes: a DOM per mutant would need too much memory
    final XmlPermXsdValidator aXsd = new XmlPermXsdValidator (m_aSchema);
    final ICommonsList <XmlPermMutant> aFailing = new CommonsArrayList <> ();
    final ICommonsList <XmlPermMutant> aOther = new CommonsArrayList <> ();
    final ICommonsSet <String> aSeen = new CommonsHashSet <> ();
    aEngine.generate (aAnalysis, x -> {
      if (x.getSchemaExpectation () == EExpectedValidity.INVALID)
        return;
      if (x.getSchematronRuleIDsToFire ().isNotEmpty ())
      {
        if (aSeen.add (x.getSchematronRuleIDsToFire ().toString ()) && aXsd.check (x).verdict () == EXsdVerdict.VALID)
          aFailing.add (new XmlPermMutant (x.getSuggestedFilename (sFinalBaseName), x.getAsBytes (), x.getSchematronRuleIDsToFire ()));
      }
      else
        if (aXsd.check (x).verdict () == EXsdVerdict.VALID)
          aOther.add (new XmlPermMutant (x.getSuggestedFilename (sFinalBaseName), x.getAsBytes (), x.getSchematronRuleIDsToFire ()));
    });
    final ICommonsList <XmlPermMutant> aSelected = _getSpread (aFailing, m_nMaxMutants);
    aSelected.addAll (_getSpread (aOther, m_nMaxMutants - aSelected.size ()));
    return new XmlPermMutantsResult (aSelected, aFailing.size (), aOther.size (), aErrors);
  }
}
