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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.cache.regex.RegExHelper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedSet;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.api.IMutatorSpi;
import com.helger.xmlperm.api.MutationParameters;

/**
 * A single mutation declaration found in a document, together with its resolved targets and the
 * variants created for them.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class MutationDeclaration
{
  /**
   * A single resolved target of a declaration with its variants.
   *
   * @author Philip Helger
   */
  public static final class Target
  {
    private final MutationTarget m_aTarget;
    private final ICommonsList <IMutationVariant> m_aVariants;
    private TargetLocator m_aLocator;

    Target (@NonNull final MutationTarget aTarget, @NonNull final ICommonsList <IMutationVariant> aVariants)
    {
      m_aTarget = aTarget;
      m_aVariants = aVariants;
    }

    /**
     * @return The target in the analysed document. Never <code>null</code>.
     */
    @NonNull
    public MutationTarget getTarget ()
    {
      return m_aTarget;
    }

    /**
     * @return The variants created for this target. Never <code>null</code>.
     */
    @NonNull
    @ReturnsMutableCopy
    public ICommonsList <IMutationVariant> getAllVariants ()
    {
      return m_aVariants.getClone ();
    }

    /**
     * @return The number of variants of this target. Always &ge; 0.
     */
    @Nonnegative
    public int getVariantCount ()
    {
      return m_aVariants.size ();
    }

    @NonNull
    IMutationVariant getVariantAt (final int nIndex)
    {
      return m_aVariants.get (nIndex);
    }

    @Nullable
    TargetLocator getLocator ()
    {
      return m_aLocator;
    }

    void setLocator (@NonNull final TargetLocator aLocator)
    {
      m_aLocator = aLocator;
    }
  }

  private final int m_nIndex;
  private final String m_sPiTarget;
  private final int m_nLineNumber;
  private MutationParameters m_aParams;
  private IMutatorSpi m_aMutator;
  private final ICommonsList <Target> m_aTargets = new CommonsArrayList <> ();
  private boolean m_bHasErrors = false;
  private XmlPermRecompute m_aRecompute;

  MutationDeclaration (@Nonnegative final int nIndex,
                       @NonNull final String sPiTarget,
                       final int nLineNumber)
  {
    m_nIndex = nIndex;
    m_sPiTarget = sPiTarget;
    m_nLineNumber = nLineNumber;
  }

  /**
   * @return The 1-based index of the declaration in document order. It is part of the names of the
   *         generated files.
   */
  @Nonnegative
  public int getIndex ()
  {
    return m_nIndex;
  }

  /**
   * @return The processing instruction target, {@link CXmlPerm#PI_TARGET_XMUTE} or
   *         {@link CXmlPerm#PI_TARGET_XMLPERM}. Never <code>null</code>.
   */
  @NonNull
  public String getPiTarget ()
  {
    return m_sPiTarget;
  }

  /**
   * @return The 1-based line number where the declaration starts, or -1 if unknown.
   */
  public int getLineNumber ()
  {
    return m_nLineNumber;
  }

  /**
   * @return The parsed parameters, or <code>null</code> if the declaration has a syntax error.
   */
  @Nullable
  public MutationParameters getParameters ()
  {
    return m_aParams;
  }

  void setParameters (@NonNull final MutationParameters aParams)
  {
    m_aParams = aParams;
  }

  /**
   * @return The mutator name from the declaration, or <code>null</code> if the declaration has a
   *         syntax error or no mutator.
   */
  @Nullable
  public String getMutatorName ()
  {
    return m_aParams == null ? null : m_aParams.getFirst (CXmlPerm.KEY_MUTATOR);
  }

  /**
   * @return The value of the <code>id</code> key or <code>null</code>.
   */
  @Nullable
  public String getID ()
  {
    return m_aParams == null ? null : m_aParams.getFirst (CXmlPerm.KEY_ID);
  }

  /**
   * @return The value of the <code>description</code> key or <code>null</code>.
   */
  @Nullable
  public String getDescription ()
  {
    return m_aParams == null ? null : m_aParams.getFirst (CXmlPerm.KEY_DESCRIPTION);
  }

  @NonNull
  private ICommonsOrderedSet <String> _getRuleIDs (@NonNull final String sKey)
  {
    final ICommonsOrderedSet <String> ret = new CommonsLinkedHashSet <> ();
    if (m_aParams != null)
      for (final String sValue : m_aParams.getAll (sKey))
        if (sValue != null)
          for (final String sID : RegExHelper.getSplitToArray (sValue.trim (), "\\s+"))
            if (!sID.isEmpty ())
              ret.add (sID);
    return ret;
  }

  /**
   * @return The IDs of the Schematron rules that must not fire for a document with this mutation,
   *         from the key <code>schematron-valid</code> (separated by whitespace). Never
   *         <code>null</code> but maybe empty.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsOrderedSet <String> getSchematronValidRuleIDs ()
  {
    return _getRuleIDs (CXmlPerm.KEY_SCHEMATRON_VALID);
  }

  /**
   * @return The IDs of the Schematron rules that must fire for a document with this mutation, from
   *         the key <code>schematron-invalid</code> (separated by whitespace). Never
   *         <code>null</code> but maybe empty.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsOrderedSet <String> getSchematronInvalidRuleIDs ()
  {
    return _getRuleIDs (CXmlPerm.KEY_SCHEMATRON_INVALID);
  }

  /**
   * @return <code>true</code> if a document with this mutation must fire exactly the Schematron
   *         rules that fire for the document without mutations (flag
   *         <code>schematron-unchanged</code>).
   */
  public boolean isSchematronUnchanged ()
  {
    return m_aParams != null && m_aParams.has (CXmlPerm.KEY_SCHEMATRON_UNCHANGED);
  }

  /**
   * @return The expected XML Schema validation result of a document with this mutation, from the
   *         flags <code>schema-valid</code> and <code>schema-invalid</code>. Never
   *         <code>null</code>.
   */
  @NonNull
  public EExpectedValidity getSchemaExpectation ()
  {
    if (m_aParams != null)
    {
      if (m_aParams.has (CXmlPerm.KEY_SCHEMA_VALID))
        return EExpectedValidity.VALID;
      if (m_aParams.has (CXmlPerm.KEY_SCHEMA_INVALID))
        return EExpectedValidity.INVALID;
    }
    return EExpectedValidity.UNSPECIFIED;
  }

  /**
   * @return The resolved mutator, or <code>null</code> if it is unknown.
   */
  @Nullable
  public IMutatorSpi getMutator ()
  {
    return m_aMutator;
  }

  /**
   * @return The <code>recompute-*</code> pairs, <code>null</code> if the declaration has none.
   */
  @Nullable
  XmlPermRecompute getRecompute ()
  {
    return m_aRecompute;
  }

  /**
   * @return <code>true</code> if the declaration recomputes values after its mutation.
   */
  public boolean hasRecompute ()
  {
    return m_aRecompute != null;
  }

  void setRecompute (@NonNull final XmlPermRecompute aRecompute)
  {
    m_aRecompute = aRecompute;
  }

  void setMutator (@NonNull final IMutatorSpi aMutator)
  {
    m_aMutator = aMutator;
  }

  /**
   * @return All resolved targets with their variants. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <Target> getAllTargets ()
  {
    return m_aTargets.getClone ();
  }

  void addTarget (@NonNull final Target aTarget)
  {
    m_aTargets.add (aTarget);
  }

  @NonNull
  ICommonsList <Target> targets ()
  {
    return m_aTargets;
  }

  /**
   * @return The total number of variants over all targets. Each variant creates one document in
   *         single mode.
   */
  @Nonnegative
  public int getVariantCount ()
  {
    int ret = 0;
    for (final Target aTarget : m_aTargets)
      ret += aTarget.getVariantCount ();
    return ret;
  }

  /**
   * @return <code>true</code> if at least one error was reported for this declaration.
   */
  public boolean hasErrors ()
  {
    return m_bHasErrors;
  }

  void setHasErrors ()
  {
    m_bHasErrors = true;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("Index", m_nIndex)
                                       .append ("PiTarget", m_sPiTarget)
                                       .append ("LineNumber", m_nLineNumber)
                                       .append ("Params", m_aParams)
                                       .append ("Targets", m_aTargets.size ())
                                       .append ("HasErrors", m_bHasErrors)
                                       .getToString ();
  }
}
