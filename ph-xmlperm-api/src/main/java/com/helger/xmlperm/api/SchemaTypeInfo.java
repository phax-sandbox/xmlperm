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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.collection.commons.ICommonsList;

/**
 * What a schema says about the character content of a mutation target: the simple type that
 * governs it, reduced to the values mutators need. Bounds include the ones implied by built-in
 * types (e.g. 1 as lower bound of <code>xs:positiveInteger</code>). Created by an
 * {@link ISchemaTypeSource}.
 *
 * @param builtinType
 *        The local name of the nearest built-in XML Schema type the type is derived from (or is),
 *        e.g. <code>decimal</code>, <code>int</code>, <code>date</code> or <code>string</code>.
 * @param typeName
 *        A display name of the type itself, e.g. <code>{urn:x}Amount</code>, or
 *        <code>anonymous</code>. Used in messages only.
 * @param minInclusive
 *        The inclusive lower bound, lexical. May be <code>null</code>.
 * @param maxInclusive
 *        The inclusive upper bound, lexical. May be <code>null</code>.
 * @param minExclusive
 *        The exclusive lower bound, lexical. May be <code>null</code>.
 * @param maxExclusive
 *        The exclusive upper bound, lexical. May be <code>null</code>.
 * @param totalDigits
 *        The maximum number of digits. May be <code>null</code>.
 * @param fractionDigits
 *        The maximum number of fraction digits. May be <code>null</code>.
 * @param enumeration
 *        The allowed values, empty if not restricted. Never <code>null</code>.
 * @param explicitTimezone
 *        The XSD 1.1 explicitTimezone facet: <code>required</code>, <code>prohibited</code> or
 *        <code>optional</code>; <code>null</code> if not set.
 * @param patterns
 *        The pattern facets (XSD regular expressions): one entry per restriction step, nearest
 *        first. A value must match every entry, and within an entry one of its alternatives. Empty
 *        if not restricted. Never <code>null</code>.
 * @param variety
 *        <code>atomic</code>, <code>list</code> or <code>union</code>. For a list,
 *        {@link #builtinType()} is the one of the item type, and the length facets count items.
 * @param length
 *        The length facet, <code>null</code> if not set.
 * @param minLength
 *        The minLength facet, <code>null</code> if not set.
 * @param maxLength
 *        The maxLength facet, <code>null</code> if not set.
 * @author Philip Helger
 */
public record SchemaTypeInfo (@NonNull @Nonempty String builtinType,
                              @NonNull @Nonempty String typeName,
                              @Nullable String minInclusive,
                              @Nullable String maxInclusive,
                              @Nullable String minExclusive,
                              @Nullable String maxExclusive,
                              @Nullable Integer totalDigits,
                              @Nullable Integer fractionDigits,
                              @NonNull ICommonsList <String> enumeration,
                              @Nullable String explicitTimezone,
                              @NonNull ICommonsList <ICommonsList <String>> patterns,
                              @NonNull @Nonempty String variety,
                              @Nullable Integer length,
                              @Nullable Integer minLength,
                              @Nullable Integer maxLength)
{
  /** The variety of an atomic type */
  public static final String VARIETY_ATOMIC = "atomic";

  /**
   * @return <code>true</code> if the variety is atomic.
   */
  public boolean isAtomic ()
  {
    return VARIETY_ATOMIC.equals (variety);
  }
}
