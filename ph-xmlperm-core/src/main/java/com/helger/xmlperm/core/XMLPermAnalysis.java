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
import org.w3c.dom.Document;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.diagnostics.error.list.IErrorList;

/**
 * The result of analysing a single XML document: the declarations with their targets and variants
 * and all errors and warnings. Only an analysis without errors can be used to generate documents.
 * <p>
 * After a successful analysis the document no longer contains the declaration processing
 * instructions. It is the base document that is copied for every generated document.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class XMLPermAnalysis
{
  private final String m_sResourceID;
  private final Document m_aDoc;
  private final ICommonsList <MutationDeclaration> m_aDeclarations;
  private final ErrorList m_aErrorList;
  private final long m_nSeed;
  private final ESeedSource m_eSeedSource;
  private final String m_sNotation;
  private final EXPathVersion m_eXPathVersion;

  XMLPermAnalysis (@Nullable final String sResourceID,
                   @Nullable final Document aDoc,
                   @NonNull final ICommonsList <MutationDeclaration> aDeclarations,
                   @NonNull final ErrorList aErrorList,
                   final long nSeed,
                   @NonNull final ESeedSource eSeedSource,
                   @Nullable final String sNotation,
                   @NonNull final EXPathVersion eXPathVersion)
  {
    m_sResourceID = sResourceID;
    m_aDoc = aDoc;
    m_aDeclarations = aDeclarations;
    m_aErrorList = aErrorList;
    m_nSeed = nSeed;
    m_eSeedSource = eSeedSource;
    m_sNotation = sNotation;
    m_eXPathVersion = eXPathVersion;
  }

  /**
   * @return The seed that was used for the random values: the explicitly set seed of the settings,
   *         else the seed of the document declaration, else the default seed.
   */
  public long getSeed ()
  {
    return m_nSeed;
  }

  /**
   * @return Where {@link #getSeed()} comes from. Never <code>null</code>.
   */
  @NonNull
  public ESeedSource getSeedSource ()
  {
    return m_eSeedSource;
  }

  /**
   * @return The XPath version of the <code>xpath</code> expressions, from the document declaration
   *         or the default. Never <code>null</code>.
   */
  @NonNull
  public EXPathVersion getXPathVersion ()
  {
    return m_eXPathVersion;
  }

  /**
   * @return The processing instruction target selected by the document declaration, or
   *         <code>null</code> if the document has no notation.
   */
  @Nullable
  public String getNotation ()
  {
    return m_sNotation;
  }

  /**
   * @return The resource ID passed to the analysis, e.g. the file name. May be <code>null</code>.
   */
  @Nullable
  public String getResourceID ()
  {
    return m_sResourceID;
  }

  /**
   * @return The parsed document or <code>null</code> if the document is not well-formed.
   */
  @Nullable
  public Document getDocument ()
  {
    return m_aDoc;
  }

  /**
   * @return All declarations in document order. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <MutationDeclaration> getAllDeclarations ()
  {
    return m_aDeclarations.getClone ();
  }

  @NonNull
  ICommonsList <MutationDeclaration> declarations ()
  {
    return m_aDeclarations;
  }

  /**
   * @return All errors and warnings, in the order they were found. Never <code>null</code>.
   */
  @NonNull
  public IErrorList getErrorList ()
  {
    return m_aErrorList;
  }

  /**
   * @return <code>true</code> if at least one error (not only warnings) was found.
   */
  public boolean hasErrors ()
  {
    return m_aErrorList.containsAtLeastOneError ();
  }

  /**
   * @return The total number of variants of all declarations. This is the number of documents
   *         created in single mode.
   */
  public long getTotalVariantCount ()
  {
    long ret = 0;
    for (final MutationDeclaration aDecl : m_aDeclarations)
      ret += aDecl.getVariantCount ();
    return ret;
  }

  /**
   * @return The product of the variant counts of all declarations that have at least one variant.
   *         This is the number of documents created in combine mode. 0 if no declaration has a
   *         variant, {@link Long#MAX_VALUE} if the product does not fit into a long.
   */
  public long getCombinationCount ()
  {
    long ret = 0;
    for (final MutationDeclaration aDecl : m_aDeclarations)
    {
      final int nCount = aDecl.getVariantCount ();
      if (nCount > 0)
      {
        if (ret == 0)
          ret = nCount;
        else
          try
          {
            ret = Math.multiplyExact (ret, nCount);
          }
          catch (final ArithmeticException ex)
          {
            return Long.MAX_VALUE;
          }
      }
    }
    return ret;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("ResourceID", m_sResourceID)
                                       .append ("Declarations", m_aDeclarations)
                                       .append ("ErrorList", m_aErrorList)
                                       .append ("Seed", m_nSeed)
                                       .append ("SeedSource", m_eSeedSource)
                                       .appendIfNotNull ("Notation", m_sNotation)
                                       .append ("XPathVersion", m_eXPathVersion)
                                       .getToString ();
  }
}
