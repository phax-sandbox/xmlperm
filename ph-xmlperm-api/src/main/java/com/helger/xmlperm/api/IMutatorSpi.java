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
package com.helger.xmlperm.api;

import java.util.Set;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.IsSPIInterface;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.ICommonsList;

/**
 * SPI interface for a mutator. A mutator is referenced by name from the <code>mutator</code> key
 * of a mutation declaration. For each resolved target it creates the list of variants, each of
 * which produces one mutated document.
 * <p>
 * Implementations are discovered via {@link java.util.ServiceLoader}. They must be stateless and
 * thread-safe, because one instance is shared by all declarations.
 *
 * @author Philip Helger
 */
@IsSPIInterface
public interface IMutatorSpi
{
  /**
   * @return The main name of the mutator, as used in the <code>mutator</code> key. Lower case.
   *         Never <code>null</code> nor empty.
   */
  @NonNull
  @Nonempty
  String getName ();

  /**
   * @return Alternative names of the mutator, e.g. for compatibility with xml-mutate. Lower case.
   *         Never <code>null</code> but maybe empty.
   */
  @NonNull
  @ReturnsMutableCopy
  ICommonsList <String> getAllAliases ();

  /**
   * @return A short English description of the mutator. Never <code>null</code> nor empty.
   */
  @NonNull
  @Nonempty
  String getDescription ();

  /**
   * @return The target types this mutator can be applied to. Never <code>null</code> nor empty.
   */
  @NonNull
  @ReturnsMutableCopy
  Set <EMutationTargetType> getAllSupportedTargetTypes ();

  /**
   * @return <code>true</code> if this mutator accepts attribute targets whose attribute does not
   *         exist, <code>false</code> if a missing attribute is an error.
   */
  default boolean isSupportingAbsentAttribute ()
  {
    return false;
  }

  /**
   * @return The mutator specific parameters, in documentation order. The common keys of every
   *         declaration (like <code>mutator</code> or <code>xpath</code>) are not part of it.
   *         Never <code>null</code> but maybe empty.
   */
  @NonNull
  @ReturnsMutableCopy
  ICommonsList <MutatorParam> getAllParams ();

  /**
   * Create all variants for a single target. This method may only read the target, never modify
   * it. Problems are reported via {@link IMutationContext#error(String)}; in that case the
   * returned list is ignored.
   *
   * @param aContext
   *        The declaration context with parameters, namespace context and random generator. Never
   *        <code>null</code>.
   * @param aTarget
   *        The target in the original document. Never <code>null</code>. Its type is one of
   *        {@link #getAllSupportedTargetTypes()}.
   * @return The variants in a stable order. Never <code>null</code>. An empty list is only valid
   *         if an error or a warning was reported.
   */
  @NonNull
  @ReturnsMutableCopy
  ICommonsList <IMutationVariant> createVariants (@NonNull IMutationContext aContext,
                                                  @NonNull IMutationTarget aTarget);
}
