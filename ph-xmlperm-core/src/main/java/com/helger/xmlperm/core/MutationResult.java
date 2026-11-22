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
package com.helger.xmlperm.core;

import java.io.IOException;
import java.io.OutputStream;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Document;

import com.helger.annotation.Nonempty;
import com.helger.annotation.Nonnegative;
import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedSet;

/**
 * A single generated document. In single mode it contains exactly one applied mutation, in combine
 * mode one per declaration.
 * <p>
 * The document is owned by the result and not shared with any other result, so a consumer may keep
 * or modify it.
 *
 * @author Philip Helger
 */
@Immutable
public final class MutationResult
{
  /**
   * A mutation that was applied to create the result document.
   *
   * @param declaration
   *        The declaration. Never <code>null</code>.
   * @param variantIndex
   *        The 1-based index of the variant within all variants of the declaration (counted over
   *        all targets).
   * @param variantName
   *        The name of the variant. Never <code>null</code>.
   * @param knownInvalid
   *        <code>true</code> if the mutator knows the variant to be invalid (see
   *        {@link com.helger.xmlperm.api.IMutationVariant#isKnownInvalid()}).
   * @param recomputed
   *        The values recomputed after the variant was applied (<code>recompute-xpath</code> and
   *        <code>recompute-value</code>), one <code>xpath = 'value'</code> per pair. Empty if the
   *        declaration recomputes nothing.
   * @author Philip Helger
   */
  public record AppliedMutation (@NonNull MutationDeclaration declaration,
                                 @Nonnegative int variantIndex,
                                 @NonNull @Nonempty String variantName,
                                 boolean knownInvalid,
                                 @NonNull ICommonsList <String> recomputed)
  {
    /**
     * @return The expectation of the declaration if it has one, else "invalid" for a variant known
     *         to be invalid, else unspecified. Never <code>null</code>.
     */
    @NonNull
    public EExpectedValidity getSchemaExpectation ()
    {
      final EExpectedValidity eDeclared = declaration.getSchemaExpectation ();
      if (eDeclared != EExpectedValidity.UNSPECIFIED)
        return eDeclared;
      return knownInvalid ? EExpectedValidity.INVALID : EExpectedValidity.UNSPECIFIED;
    }

    /**
     * @return <code>true</code> if the expectation is derived from the variant, not declared.
     */
    public boolean isSchemaExpectationDerived ()
    {
      return knownInvalid && declaration.getSchemaExpectation () == EExpectedValidity.UNSPECIFIED;
    }
  }

  private final int m_nIndex;
  private final boolean m_bCombined;
  private final ICommonsList <AppliedMutation> m_aAppliedMutations;
  private final Document m_aDoc;

  MutationResult (@Nonnegative final int nIndex,
                  final boolean bCombined,
                  @NonNull final ICommonsList <AppliedMutation> aAppliedMutations,
                  @NonNull final Document aDoc)
  {
    m_nIndex = nIndex;
    m_bCombined = bCombined;
    m_aAppliedMutations = aAppliedMutations;
    m_aDoc = aDoc;
  }

  /**
   * @return The 1-based index of this result within all results of the same input document.
   */
  @Nonnegative
  public int getIndex ()
  {
    return m_nIndex;
  }

  /**
   * @return <code>true</code> if this result was created in combine mode.
   */
  public boolean isCombined ()
  {
    return m_bCombined;
  }

  /**
   * @return The applied mutations, in declaration order. Exactly one in single mode. Never
   *         <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <AppliedMutation> getAllAppliedMutations ()
  {
    return m_aAppliedMutations.getClone ();
  }

  /**
   * Get the expected XML Schema validation result of this document. With a single mutation it is
   * the expectation of its declaration, or "invalid" if the declaration has none and the variant is
   * known to be invalid (see {@link AppliedMutation#getSchemaExpectation()}). With several
   * mutations (combine mode) the document is expected to be invalid if at least one mutation
   * expects invalid, valid if all mutations expect valid, and unspecified otherwise.
   *
   * @return The expectation. Never <code>null</code>.
   */
  @NonNull
  public EExpectedValidity getSchemaExpectation ()
  {
    boolean bAllValid = true;
    for (final AppliedMutation aApplied : m_aAppliedMutations)
    {
      final EExpectedValidity eExpected = aApplied.getSchemaExpectation ();
      if (eExpected == EExpectedValidity.INVALID)
        return EExpectedValidity.INVALID;
      if (eExpected != EExpectedValidity.VALID)
        bAllValid = false;
    }
    return bAllValid && m_aAppliedMutations.isNotEmpty () ? EExpectedValidity.VALID : EExpectedValidity.UNSPECIFIED;
  }

  /**
   * @return The IDs of the Schematron rules that must fire for this document: the
   *         <code>schematron-invalid</code> IDs of all applied mutations. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsOrderedSet <String> getSchematronRuleIDsToFire ()
  {
    final ICommonsOrderedSet <String> ret = new CommonsLinkedHashSet <> ();
    for (final AppliedMutation aApplied : m_aAppliedMutations)
      ret.addAll (aApplied.declaration ().getSchematronInvalidRuleIDs ());
    return ret;
  }

  /**
   * @return The IDs of the Schematron rules that must not fire for this document: the
   *         <code>schematron-valid</code> IDs of all applied mutations, except those another
   *         mutation expects to fire. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsOrderedSet <String> getSchematronRuleIDsNotToFire ()
  {
    final ICommonsOrderedSet <String> aToFire = getSchematronRuleIDsToFire ();
    final ICommonsOrderedSet <String> ret = new CommonsLinkedHashSet <> ();
    for (final AppliedMutation aApplied : m_aAppliedMutations)
      for (final String sID : aApplied.declaration ().getSchematronValidRuleIDs ())
        if (!aToFire.contains (sID))
          ret.add (sID);
    return ret;
  }

  /**
   * @return <code>true</code> if this document must fire exactly the Schematron rules that fire for
   *         the document without mutations: all applied mutations declare
   *         <code>schematron-unchanged</code>. In combine mode a mutation with that flag next to
   *         others without it adds no expectation.
   */
  public boolean isSchematronUnchanged ()
  {
    if (m_aAppliedMutations.isEmpty ())
      return false;
    for (final AppliedMutation aApplied : m_aAppliedMutations)
      if (!aApplied.declaration ().isSchematronUnchanged ())
        return false;
    return true;
  }

  /**
   * @return <code>true</code> if the expectation is "invalid" only because of variants known to be
   *         invalid, without a declaration expecting invalid.
   */
  public boolean isSchemaExpectationDerived ()
  {
    if (getSchemaExpectation () != EExpectedValidity.INVALID)
      return false;
    for (final AppliedMutation aApplied : m_aAppliedMutations)
      if (aApplied.declaration ().getSchemaExpectation () == EExpectedValidity.INVALID)
        return false;
    return true;
  }

  /**
   * @return The generated document. Never <code>null</code>.
   */
  @NonNull
  public Document getDocument ()
  {
    return m_aDoc;
  }

  /**
   * Get the suggested file name of this result. In single mode it is
   * <code>&lt;base&gt;-&lt;declaration&gt;-&lt;variant&gt;.xml</code>, in combine mode
   * <code>&lt;base&gt;-c&lt;index&gt;.xml</code>, with 1-based numbers.
   *
   * @param sBaseName
   *        The base name, usually the input file name without extension. May neither be
   *        <code>null</code> nor empty.
   * @return The file name. Never <code>null</code>.
   */
  @NonNull
  @Nonempty
  public String getSuggestedFilename (@NonNull @Nonempty final String sBaseName)
  {
    if (m_bCombined)
      return sBaseName + "-c" + m_nIndex + ".xml";
    final AppliedMutation aApplied = m_aAppliedMutations.getFirstOrNull ();
    return sBaseName + "-" + aApplied.declaration ().getIndex () + "-" + aApplied.variantIndex () + ".xml";
  }

  /**
   * Serialise the document to a stream with {@link XmlPermSerializer}. The stream is not closed.
   *
   * @param aOS
   *        The stream to write to. May not be <code>null</code>.
   * @throws IOException
   *         in case of a write error
   */
  public void writeTo (@NonNull final OutputStream aOS) throws IOException
  {
    XmlPermSerializer.write (m_aDoc, aOS);
  }

  /**
   * @return The document serialised with {@link XmlPermSerializer}. Never <code>null</code>.
   */
  public byte @NonNull [] getAsBytes ()
  {
    return XmlPermSerializer.getAsBytes (m_aDoc);
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("Index", m_nIndex)
                                       .append ("Combined", m_bCombined)
                                       .append ("AppliedMutations", m_aAppliedMutations)
                                       .getToString ();
  }
}
