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

import java.util.List;
import java.util.Set;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.io.resource.inmemory.ReadableResourceByteArray;
import com.helger.schematron.ISchematronResource;
import com.helger.schematron.svrl.AbstractSVRLMessage;
import com.helger.schematron.svrl.SVRLHelper;
import com.helger.schematron.svrl.SVRLSuccessfulReport;
import com.helger.schematron.svrl.jaxb.SchematronOutputType;
import com.helger.xmlperm.core.MutationResult;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermSerializer;

/**
 * Validates generated documents with one or more Schematrons and compares the fired rules with the
 * expectations of the declarations: the rules of <code>schematron-invalid</code> must fire, the
 * rules of <code>schematron-valid</code> must not. The Schematrons are given as ready
 * {@link ISchematronResource}s, so the caller chooses the conversion (ISO skeleton, SchXslt,
 * SchXslt2, precompiled XSLT) and the XSLT processor (phoxtrot, Saxon) - this module only needs
 * the ph-schematron API. Validation works on the serialised bytes, so it judges exactly what is
 * written.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class XmlPermSchematronValidator
{
  private final ICommonsList <ISchematronResource> m_aSchematrons;

  /**
   * Constructor
   *
   * @param aSchematrons
   *        The Schematrons. May neither be <code>null</code> nor empty.
   */
  public XmlPermSchematronValidator (@NonNull final List <? extends ISchematronResource> aSchematrons)
  {
    ValueEnforcer.notEmptyNoNullValue (aSchematrons, "Schematrons");
    m_aSchematrons = new CommonsArrayList <> (aSchematrons);
  }

  /**
   * Validate a document.
   *
   * @param aXML
   *        The serialised document. May not be <code>null</code>.
   * @param aToFire
   *        The IDs of the rules that must fire. May not be <code>null</code>.
   * @param aNotToFire
   *        The IDs of the rules that must not fire. May not be <code>null</code>.
   * @return The result. Never <code>null</code>.
   */
  @NonNull
  public SchematronCheckResult check (final byte @NonNull [] aXML,
                                      @NonNull final Set <String> aToFire,
                                      @NonNull final Set <String> aNotToFire)
  {
    final ICommonsList <SchematronFiredRule> aFired = new CommonsArrayList <> ();
    String sError = null;
    for (final ISchematronResource aSchematron : m_aSchematrons)
      try
      {
        final SchematronOutputType aSVRL = aSchematron.applySchematronValidationToSVRL (new ReadableResourceByteArray (aXML));
        if (aSVRL == null)
          sError = "The Schematron '" + aSchematron.getID () + "' could not be applied";
        else
          for (final AbstractSVRLMessage aMsg : SVRLHelper.getAllFailedAssertionsAndSuccessfulReports (aSVRL))
            aFired.add (new SchematronFiredRule (aMsg.getID (),
                                                 aMsg instanceof SVRLSuccessfulReport,
                                                 aMsg.getFlag () == null ? null : aMsg.getFlag ().getID (),
                                                 aMsg.getLocation (),
                                                 aMsg.getTest (),
                                                 aMsg.getText ()));
      }
      catch (final Exception ex)
      {
        sError = "The Schematron '" + aSchematron.getID () + "' could not be applied: " + ex.getMessage ();
      }
    return new SchematronCheckResult (new CommonsLinkedHashSet <> (aToFire), new CommonsLinkedHashSet <> (aNotToFire), aFired, sError);
  }

  /**
   * Validate a generated document against the expectations of its applied mutations.
   *
   * @param aResult
   *        The generated document. May not be <code>null</code>.
   * @param aBytes
   *        The bytes as written. May not be <code>null</code>.
   * @return The result. Never <code>null</code>.
   */
  @NonNull
  public SchematronCheckResult check (@NonNull final MutationResult aResult, final byte @NonNull [] aBytes)
  {
    return check (aBytes, aResult.getSchematronRuleIDsToFire (), aResult.getSchematronRuleIDsNotToFire ());
  }

  /**
   * Validate the analysed document without mutations, for information: it has no expectations.
   *
   * @param aAnalysis
   *        The analysis. May not be <code>null</code>.
   * @return The result. Never <code>null</code>.
   */
  @NonNull
  public SchematronCheckResult checkBaseDocument (@NonNull final XmlPermAnalysis aAnalysis)
  {
    return check (XmlPermSerializer.getAsBytes (aAnalysis.getDocument ()), Set.of (), Set.of ());
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).append ("Schematrons", m_aSchematrons).getToString ();
  }
}
