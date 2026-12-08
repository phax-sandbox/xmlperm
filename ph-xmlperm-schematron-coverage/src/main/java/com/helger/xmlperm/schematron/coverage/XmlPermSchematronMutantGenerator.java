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
import java.util.function.Supplier;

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
   * Keeps an evenly spread part of the mutants passed in, with memory bound by the maximum instead
   * of the number of mutants: the n-th mutant is kept if n is a multiple of the stride, and when
   * more than twice the maximum are kept, every second one is dropped and the stride doubles. A
   * mutant that is not kept is never serialised.
   */
  private static final class SpreadCollector
  {
    private final long m_nLimit;
    private final ICommonsList <XmlPermMutant> m_aKept = new CommonsArrayList <> ();
    private long m_nStride = 1;
    private int m_nCount;

    SpreadCollector (final int nMax)
    {
      m_nLimit = 2L * nMax;
    }

    /**
     * Count a mutant and keep it if it is on the stride.
     */
    void add (@NonNull final Supplier <XmlPermMutant> aMutant)
    {
      final long nIndex = m_nCount++;
      if (nIndex % m_nStride != 0)
        return;
      m_aKept.add (aMutant.get ());
      if (m_aKept.size () > m_nLimit)
      {
        final ICommonsList <XmlPermMutant> aThinned = new CommonsArrayList <> ();
        for (int i = 0; i < m_aKept.size (); i += 2)
          aThinned.add (m_aKept.get (i));
        m_aKept.setAll (aThinned);
        m_nStride *= 2;
      }
    }

    int getCount ()
    {
      return m_nCount;
    }

    @NonNull
    ICommonsList <XmlPermMutant> getKept ()
    {
      return m_aKept;
    }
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

    // Kept as bytes: a DOM per mutant would need too much memory. Only a spread part is kept, so
    // that large instances with many mutants do not need memory per mutant.
    final XmlPermXsdValidator aXsd = new XmlPermXsdValidator (m_aSchema);
    final SpreadCollector aFailing = new SpreadCollector (m_nMaxMutants);
    final SpreadCollector aOther = new SpreadCollector (m_nMaxMutants);
    final ICommonsSet <String> aSeen = new CommonsHashSet <> ();
    aEngine.generate (aAnalysis, x -> {
      if (x.getSchemaExpectation () == EExpectedValidity.INVALID)
        return;
      if (x.getSchematronRuleIDsToFire ().isNotEmpty ())
      {
        if (aSeen.add (x.getSchematronRuleIDsToFire ().toString ()) && aXsd.check (x).verdict () == EXsdVerdict.VALID)
          aFailing.add ( () -> new XmlPermMutant (x.getSuggestedFilename (sFinalBaseName),
                                                  x.getAsBytes (),
                                                  x.getSchematronRuleIDsToFire ()));
      }
      else
        if (aXsd.check (x).verdict () == EXsdVerdict.VALID)
          aOther.add ( () -> new XmlPermMutant (x.getSuggestedFilename (sFinalBaseName),
                                                x.getAsBytes (),
                                                x.getSchematronRuleIDsToFire ()));
    });
    final ICommonsList <XmlPermMutant> aSelected = _getSpread (aFailing.getKept (), m_nMaxMutants);
    aSelected.addAll (_getSpread (aOther.getKept (), m_nMaxMutants - aSelected.size ()));
    return new XmlPermMutantsResult (aSelected, aFailing.getCount (), aOther.getCount (), aErrors);
  }
}
