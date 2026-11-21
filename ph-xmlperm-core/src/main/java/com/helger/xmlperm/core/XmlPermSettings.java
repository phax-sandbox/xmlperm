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

import java.nio.file.Path;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonnegative;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.ISchemaTypeSource;
import com.helger.xmlperm.api.IXPathEvaluator;

/**
 * Settings for {@link XmlPermEngine}.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class XmlPermSettings
{
  /** The default seed for random values */
  public static final long DEFAULT_SEED = 0;
  /** By default each generated document contains exactly one mutation */
  public static final boolean DEFAULT_COMBINE = false;
  /** The default maximum number of documents in combine mode */
  public static final long DEFAULT_MAX_COMBINATIONS = 10_000;

  private long m_nSeed = DEFAULT_SEED;
  private boolean m_bSeedExplicit = false;
  private boolean m_bCombine = DEFAULT_COMBINE;
  private long m_nMaxCombinations = DEFAULT_MAX_COMBINATIONS;
  private MutatorRegistry m_aMutatorRegistry = MutatorRegistry.getDefaultInstance ();
  private ISchemaTypeSource m_aSchemaTypeSource;
  private IXPathEvaluator m_aXPath31Evaluator;
  private final ICommonsList <Path> m_aResourceDirectories = new CommonsArrayList <> ();

  /**
   * Create settings with all default values.
   */
  public XmlPermSettings ()
  {}

  /**
   * @return The seed for all random values ({@link #DEFAULT_SEED} if none was set). Runs with the
   *         same seed over the same input create the same documents.
   */
  public long getSeed ()
  {
    return m_nSeed;
  }

  /**
   * @return <code>true</code> if the seed was set with {@link #setSeed(long)}. An explicit seed
   *         overrides the seed of a document declaration, the default seed does not.
   */
  public boolean isSeedExplicit ()
  {
    return m_bSeedExplicit;
  }

  /**
   * Set the seed explicitly. It overrides the seed of a document declaration.
   *
   * @param nSeed
   *        The seed for all random values.
   * @return this for chaining
   */
  @NonNull
  public XmlPermSettings setSeed (final long nSeed)
  {
    m_nSeed = nSeed;
    m_bSeedExplicit = true;
    return this;
  }

  /**
   * @return <code>true</code> to create the cartesian product of the variants of all declarations
   *         (each document contains one variant of every declaration), <code>false</code> to create
   *         one document per variant (each document contains exactly one mutation).
   */
  public boolean isCombine ()
  {
    return m_bCombine;
  }

  /**
   * @param bCombine
   *        <code>true</code> to enable combine mode.
   * @return this for chaining
   */
  @NonNull
  public XmlPermSettings setCombine (final boolean bCombine)
  {
    m_bCombine = bCombine;
    return this;
  }

  /**
   * @return The maximum number of documents in combine mode. A larger product is reported as an
   *         error during the analysis.
   */
  @Nonnegative
  public long getMaxCombinations ()
  {
    return m_nMaxCombinations;
  }

  /**
   * @param nMaxCombinations
   *        The maximum number of documents in combine mode. Must be &gt; 0.
   * @return this for chaining
   */
  @NonNull
  public XmlPermSettings setMaxCombinations (@Nonnegative final long nMaxCombinations)
  {
    ValueEnforcer.isGT0 (nMaxCombinations, "MaxCombinations");
    m_nMaxCombinations = nMaxCombinations;
    return this;
  }

  /**
   * @return The registry used to look up mutators by name. Never <code>null</code>.
   */
  @NonNull
  public MutatorRegistry getMutatorRegistry ()
  {
    return m_aMutatorRegistry;
  }

  /**
   * @param aMutatorRegistry
   *        The registry used to look up mutators by name. May not be <code>null</code>.
   * @return this for chaining
   */
  @NonNull
  public XmlPermSettings setMutatorRegistry (@NonNull final MutatorRegistry aMutatorRegistry)
  {
    ValueEnforcer.notNull (aMutatorRegistry, "MutatorRegistry");
    m_aMutatorRegistry = aMutatorRegistry;
    return this;
  }

  /**
   * @return The source of schema types for the targets, or <code>null</code> if mutators only use
   *         their parameters (the default).
   */
  @Nullable
  public ISchemaTypeSource getSchemaTypeSource ()
  {
    return m_aSchemaTypeSource;
  }

  /**
   * @param aSchemaTypeSource
   *        The source of schema types for the targets, e.g. an XML Schema. May be
   *        <code>null</code> for none.
   * @return this for chaining
   */
  @NonNull
  public XmlPermSettings setSchemaTypeSource (@Nullable final ISchemaTypeSource aSchemaTypeSource)
  {
    m_aSchemaTypeSource = aSchemaTypeSource;
    return this;
  }

  /**
   * @return The evaluator for XPath 3.1 expressions (documents with
   *         <code>xpath-version="3.1"</code>), or <code>null</code> if none is registered (the
   *         default). XPath 1.0 is always available.
   */
  @Nullable
  public IXPathEvaluator getXPath31Evaluator ()
  {
    return m_aXPath31Evaluator;
  }

  /**
   * @param aXPath31Evaluator
   *        The evaluator for XPath 3.1 expressions, e.g. the one of phoxtrot. May be
   *        <code>null</code> for none.
   * @return this for chaining
   */
  @NonNull
  public XmlPermSettings setXPath31Evaluator (@Nullable final IXPathEvaluator aXPath31Evaluator)
  {
    m_aXPath31Evaluator = aXPath31Evaluator;
    return this;
  }

  /**
   * @return The folders, besides the folder of the input document, from which declarations may read
   *         files (e.g. code lists). Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <Path> getAllResourceDirectories ()
  {
    return m_aResourceDirectories.getClone ();
  }

  /**
   * @param aDirectory
   *        A folder from which declarations may read files, including its subfolders. May not be
   *        <code>null</code>.
   * @return this for chaining
   */
  @NonNull
  public XmlPermSettings addResourceDirectory (@NonNull final Path aDirectory)
  {
    ValueEnforcer.notNull (aDirectory, "Directory");
    m_aResourceDirectories.add (aDirectory);
    return this;
  }

  /**
   * @return A copy of these settings. Never <code>null</code>.
   */
  @NonNull
  public XmlPermSettings getClone ()
  {
    final XmlPermSettings ret = new XmlPermSettings ().setCombine (m_bCombine)
                                                      .setMaxCombinations (m_nMaxCombinations)
                                                      .setMutatorRegistry (m_aMutatorRegistry)
                                                      .setSchemaTypeSource (m_aSchemaTypeSource)
                                                      .setXPath31Evaluator (m_aXPath31Evaluator);
    for (final Path aDirectory : m_aResourceDirectories)
      ret.addResourceDirectory (aDirectory);
    if (m_bSeedExplicit)
      ret.setSeed (m_nSeed);
    return ret;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("Seed", m_nSeed)
                                       .append ("SeedExplicit", m_bSeedExplicit)
                                       .append ("Combine", m_bCombine)
                                       .append ("MaxCombinations", m_nMaxCombinations)
                                       .appendIfNotNull ("SchemaTypeSource", m_aSchemaTypeSource)
                                       .appendIfNotNull ("XPath31Evaluator", m_aXPath31Evaluator)
                                       .append ("ResourceDirectories", m_aResourceDirectories)
                                       .getToString ();
  }
}
