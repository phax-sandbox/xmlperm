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
import java.util.Locale;
import java.util.Set;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedSet;
import com.helger.schematron.ISchematronResource;
import com.helger.schematron.svrl.AbstractSVRLMessage;
import com.helger.schematron.svrl.SVRLHelper;
import com.helger.schematron.svrl.SVRLSuccessfulReport;
import com.helger.schematron.svrl.jaxb.SchematronOutputType;
import com.helger.xml.sax.CollectingSAXErrorHandler;
import com.helger.xml.serialize.read.DOMReaderSettings;
import com.helger.xmlperm.core.MutationResult;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermDocumentBuilderCache;
import com.helger.xmlperm.core.XmlPermSerializer;

/**
 * Validates generated documents with one or more Schematrons and compares the fired rules with the
 * expectations of the declarations: the rules of <code>schematron-invalid</code> must fire, the
 * rules of <code>schematron-valid</code> must not, and with <code>schematron-unchanged</code>
 * exactly the rules of the document without mutations must fire. The Schematrons are given as ready
 * {@link ISchematronResource}s, so the caller chooses the conversion (ISO skeleton, SchXslt,
 * SchXslt2, precompiled XSLT) and the XSLT processor (phoxtrot, Saxon) - this module only needs
 * the ph-schematron API. Validation works on the serialised bytes, so it judges exactly what is
 * written: they are parsed once per document, with the settings ph-schematron uses for streams, and
 * the DOM is passed to all Schematrons - an entity resolver set on a Schematron resource is not used.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class XmlPermSchematronValidator
{
  /**
   * The settings of ph-schematron for documents read from a stream (comments are part of the
   * validated XML), without its entity resolver
   */
  private static final XmlPermDocumentBuilderCache BUILDERS = new XmlPermDocumentBuilderCache (new DOMReaderSettings ().setIgnoringComments (false));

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

  @NonNull
  private SchematronCheckResult _check (final byte @NonNull [] aXML,
                                        @NonNull final Set <String> aToFire,
                                        @NonNull final Set <String> aNotToFire,
                                        final boolean bUnchanged)
  {
    final ICommonsList <SchematronFiredRule> aFired = new CommonsArrayList <> ();
    String sError = null;
    // Parsed once for all Schematrons
    Document aDoc = null;
    final CollectingSAXErrorHandler aErrorHdl = new CollectingSAXErrorHandler ();
    try
    {
      aDoc = BUILDERS.parse (new InputSource (new NonBlockingByteArrayInputStream (aXML)), aErrorHdl);
      if (aErrorHdl.containsAtLeastOneError ())
      {
        sError = "The document could not be read for the Schematron validation: " + aErrorHdl.getErrorList ().getFirstOrNull ().getErrorText (Locale.ROOT);
        aDoc = null;
      }
    }
    catch (final Exception ex)
    {
      sError = "The document could not be read for the Schematron validation: " + ex.getMessage ();
    }
    if (aDoc != null)
      for (final ISchematronResource aSchematron : m_aSchematrons)
      try
      {
        final SchematronOutputType aSVRL = aSchematron.applySchematronValidationToSVRL (aDoc, null);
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
    return new SchematronCheckResult (new CommonsLinkedHashSet <> (aToFire),
                                      new CommonsLinkedHashSet <> (aNotToFire),
                                      bUnchanged,
                                      aFired,
                                      sError);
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
    return _check (aXML, aToFire, aNotToFire, false);
  }

  /**
   * Validate a generated document against the expectations of its applied mutations. Only for
   * documents without <code>schematron-unchanged</code> - see
   * {@link #check(MutationResult, byte[], SchematronCheckResult)}.
   *
   * @param aResult
   *        The generated document. May not be <code>null</code>.
   * @param aBytes
   *        The bytes as written. May not be <code>null</code>.
   * @return The result. Never <code>null</code>.
   * @throws IllegalArgumentException
   *         if the document expects <code>schematron-unchanged</code>
   */
  @NonNull
  public SchematronCheckResult check (@NonNull final MutationResult aResult, final byte @NonNull [] aBytes)
  {
    return check (aResult, aBytes, null);
  }

  /**
   * Validate a generated document against the expectations of its applied mutations.
   *
   * @param aResult
   *        The generated document. May not be <code>null</code>.
   * @param aBytes
   *        The bytes as written. May not be <code>null</code>.
   * @param aBaseCheck
   *        The result of {@link #checkBaseDocument(XmlPermAnalysis)} for the analysis of the
   *        document. Only needed if the document expects <code>schematron-unchanged</code> (see
   *        {@link MutationResult#isSchematronUnchanged()}), may be <code>null</code> otherwise.
   * @return The result. If the Schematron could not be applied to the document without mutations,
   *         an expected <code>schematron-unchanged</code> is never met. Never <code>null</code>.
   * @throws IllegalArgumentException
   *         if the document expects <code>schematron-unchanged</code> and no base check is given
   */
  @NonNull
  public SchematronCheckResult check (@NonNull final MutationResult aResult,
                                      final byte @NonNull [] aBytes,
                                      @Nullable final SchematronCheckResult aBaseCheck)
  {
    if (!aResult.isSchematronUnchanged ())
      return check (aBytes, aResult.getSchematronRuleIDsToFire (), aResult.getSchematronRuleIDsNotToFire ());

    if (aBaseCheck == null)
      throw new IllegalArgumentException ("The expectation 'schematron-unchanged' needs the check of the document without mutations");
    final ICommonsOrderedSet <String> aBaseKeys = new CommonsLinkedHashSet <> ();
    for (final SchematronFiredRule aRule : aBaseCheck.fired ())
      aBaseKeys.add (aRule.getKey ());
    final SchematronCheckResult ret = _check (aBytes, aBaseKeys, Set.of (), true);
    if (aBaseCheck.error () != null && ret.error () == null)
      return new SchematronCheckResult (ret.toFire (),
                                        ret.notToFire (),
                                        true,
                                        ret.fired (),
                                        "The expectation 'schematron-unchanged' cannot be checked: " + aBaseCheck.error ());
    return ret;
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
