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

import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.string.StringHelper;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedSet;

/**
 * The key/value pairs of a single mutation declaration, in declaration order. Keys are case
 * insensitive and stored in lower case. A key may occur more than once (e.g.
 * <code>attribute="a" attribute="b"</code>), and a key may have no value at all (a flag, e.g.
 * <code>schema-valid</code>).
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class MutationParameters
{
  /**
   * A single key/value pair.
   *
   * @param key
   *        The lower case key. Never <code>null</code>.
   * @param value
   *        The value. <code>null</code> for a flag without value.
   */
  public record Entry (@NonNull @Nonempty String key, @Nullable String value)
  {}

  private final ICommonsList <Entry> m_aEntries = new CommonsArrayList <> ();

  /**
   * Create empty parameters.
   */
  public MutationParameters ()
  {}

  /**
   * Add a new key/value pair.
   *
   * @param sKey
   *        The key. May neither be <code>null</code> nor empty. It is stored in lower case.
   * @param sValue
   *        The value. May be <code>null</code> for a flag.
   * @return this for chaining
   */
  @NonNull
  public MutationParameters add (@NonNull @Nonempty final String sKey, @Nullable final String sValue)
  {
    ValueEnforcer.notEmpty (sKey, "Key");
    m_aEntries.add (new Entry (sKey.toLowerCase (Locale.ROOT), sValue));
    return this;
  }

  /**
   * @return All entries in declaration order. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <Entry> getAllEntries ()
  {
    return m_aEntries.getClone ();
  }

  /**
   * @return The distinct keys in order of first occurrence. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsOrderedSet <String> getAllKeys ()
  {
    final ICommonsOrderedSet <String> ret = new CommonsLinkedHashSet <> ();
    for (final Entry aEntry : m_aEntries)
      ret.add (aEntry.key ());
    return ret;
  }

  /**
   * @param sKey
   *        The key to check. Case insensitive. May be <code>null</code>.
   * @return <code>true</code> if the key is present at least once, with or without value.
   */
  public boolean has (@Nullable final String sKey)
  {
    return getCount (sKey) > 0;
  }

  /**
   * @param sKey
   *        The key to check. Case insensitive. May be <code>null</code>.
   * @return The number of occurrences of the key. Always &ge; 0.
   */
  public int getCount (@Nullable final String sKey)
  {
    if (StringHelper.isEmpty (sKey))
      return 0;
    final String sRealKey = sKey.toLowerCase (Locale.ROOT);
    return m_aEntries.getCount (x -> x.key ().equals (sRealKey));
  }

  /**
   * Get the value of the first occurrence of a key.
   *
   * @param sKey
   *        The key to search. Case insensitive. May be <code>null</code>.
   * @return <code>null</code> if the key is not present or if its first occurrence has no value.
   */
  @Nullable
  public String getFirst (@Nullable final String sKey)
  {
    if (StringHelper.isNotEmpty (sKey))
    {
      final String sRealKey = sKey.toLowerCase (Locale.ROOT);
      for (final Entry aEntry : m_aEntries)
        if (aEntry.key ().equals (sRealKey))
          return aEntry.value ();
    }
    return null;
  }

  /**
   * Get the values of all occurrences of a key. Occurrences without value are skipped.
   *
   * @param sKey
   *        The key to search. Case insensitive. May be <code>null</code>.
   * @return All values in declaration order. Never <code>null</code> but maybe empty.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <String> getAll (@Nullable final String sKey)
  {
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    if (StringHelper.isNotEmpty (sKey))
    {
      final String sRealKey = sKey.toLowerCase (Locale.ROOT);
      for (final Entry aEntry : m_aEntries)
        if (aEntry.key ().equals (sRealKey) && aEntry.value () != null)
          ret.add (aEntry.value ());
    }
    return ret;
  }

  /**
   * Get the values of all occurrences of a key, with each value split by a separator. This allows
   * both <code>key="a,b"</code> and <code>key="a" key="b"</code>. Items that are empty after the
   * optional trimming are skipped.
   *
   * @param sKey
   *        The key to search. Case insensitive. May be <code>null</code>.
   * @param sSeparator
   *        The separator to split each value at. May neither be <code>null</code> nor empty.
   * @param bTrim
   *        <code>true</code> to trim each item.
   * @return All items in declaration order. Never <code>null</code> but maybe empty.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <String> getAllSplit (@Nullable final String sKey,
                                            @NonNull @Nonempty final String sSeparator,
                                            final boolean bTrim)
  {
    ValueEnforcer.notEmpty (sSeparator, "Separator");
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    for (final String sValue : getAll (sKey))
      for (final String sItem : StringHelper.getExploded (sSeparator, sValue))
      {
        final String sRealItem = bTrim ? sItem.trim () : sItem;
        if (sRealItem.length () > 0)
          ret.add (sRealItem);
      }
    return ret;
  }

  /**
   * @return <code>true</code> if no entry is present.
   */
  public boolean isEmpty ()
  {
    return m_aEntries.isEmpty ();
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("Entries", m_aEntries).getToString ();
  }
}
