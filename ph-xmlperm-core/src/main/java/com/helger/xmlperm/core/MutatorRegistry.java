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

import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.spi.ServiceLoaderHelper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.xmlperm.api.IMutatorSpi;

/**
 * The registry of all mutators, by name and alias. The default instance contains all
 * {@link IMutatorSpi} implementations found via {@link java.util.ServiceLoader}.
 *
 * @author Philip Helger
 */
@Immutable
public final class MutatorRegistry
{
  private static final class SingletonHolder
  {
    private static final MutatorRegistry INSTANCE = new MutatorRegistry (ServiceLoaderHelper.getAllSPIImplementations (IMutatorSpi.class));
  }

  private final ICommonsList <IMutatorSpi> m_aMutators = new CommonsArrayList <> ();
  private final ICommonsOrderedMap <String, IMutatorSpi> m_aByName = new CommonsLinkedHashMap <> ();

  /**
   * Create a registry with the passed mutators.
   *
   * @param aMutators
   *        The mutators to register. May not be <code>null</code>.
   * @throws IllegalArgumentException
   *         if two mutators share a name or an alias
   */
  public MutatorRegistry (@NonNull final Iterable <? extends IMutatorSpi> aMutators)
  {
    for (final IMutatorSpi aMutator : aMutators)
    {
      m_aMutators.add (aMutator);
      _register (aMutator.getName (), aMutator);
      for (final String sAlias : aMutator.getAllAliases ())
        _register (sAlias, aMutator);
    }
  }

  private void _register (@NonNull final String sName, @NonNull final IMutatorSpi aMutator)
  {
    final String sKey = sName.toLowerCase (Locale.ROOT);
    final IMutatorSpi aOld = m_aByName.put (sKey, aMutator);
    if (aOld != null)
      throw new IllegalArgumentException ("The mutator name '" + sKey + "' is used by " + aOld + " and " + aMutator);
  }

  /**
   * Find a mutator by name or alias.
   *
   * @param sName
   *        The name to search. Case insensitive. May be <code>null</code>.
   * @return <code>null</code> if no such mutator is registered.
   */
  @Nullable
  public IMutatorSpi getMutatorOfName (@Nullable final String sName)
  {
    return sName == null ? null : m_aByName.get (sName.toLowerCase (Locale.ROOT));
  }

  /**
   * @return All registered mutators sorted by name. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutatorSpi> getAllMutators ()
  {
    return m_aMutators.getClone ().getSortedInline ( (a, b) -> a.getName ().compareTo (b.getName ()));
  }

  /**
   * @return The default registry with all mutators found via the service loader. Never
   *         <code>null</code>.
   */
  @NonNull
  public static MutatorRegistry getDefaultInstance ()
  {
    return SingletonHolder.INSTANCE;
  }
}
