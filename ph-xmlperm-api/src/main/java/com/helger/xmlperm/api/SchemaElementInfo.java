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

import javax.xml.namespace.QName;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.collection.commons.ICommonsList;

/**
 * What a schema says about an element: its occurrence in the content model of its parent, its
 * declaration and the attribute uses of its type. Created by an {@link ISchemaTypeSource}.
 *
 * @param minOccurs
 *        The minimum number of occurrences in the parent, <code>null</code> if it cannot be
 *        determined (root element, nested repeated or choice groups, substitution groups,
 *        wildcards).
 * @param maxOccurs
 *        The maximum number of occurrences, {@link #UNBOUNDED} for no limit, <code>null</code> if it
 *        cannot be determined.
 * @param nillable
 *        <code>true</code> if the declaration is nillable.
 * @param defaultValue
 *        The default value of the declaration, <code>null</code> if none.
 * @param fixedValue
 *        The fixed value of the declaration, <code>null</code> if none.
 * @param attributes
 *        The attribute uses of the type. Never <code>null</code>.
 * @param declaredType
 *        The name of the type of the declaration, <code>null</code> for an anonymous type.
 * @param derivedTypes
 *        The global, not abstract types derived from the declared type - candidates for
 *        <code>xsi:type</code> (<code>block</code>/<code>final</code> may still forbid them).
 *        Never <code>null</code>.
 * @param forbiddenTypes
 *        Global types that are never allowed as <code>xsi:type</code>: the base types of the
 *        declared type and abstract derived types. Never <code>null</code>.
 * @author Philip Helger
 */
public record SchemaElementInfo (@Nullable Integer minOccurs,
                                 @Nullable Integer maxOccurs,
                                 boolean nillable,
                                 @Nullable String defaultValue,
                                 @Nullable String fixedValue,
                                 @NonNull ICommonsList <SchemaAttributeInfo> attributes,
                                 @Nullable QName declaredType,
                                 @NonNull ICommonsList <QName> derivedTypes,
                                 @NonNull ICommonsList <QName> forbiddenTypes)
{
  /** The value of {@link #maxOccurs()} for no limit */
  public static final int UNBOUNDED = -1;

  /**
   * @param aName
   *        The attribute name. May not be <code>null</code>.
   * @return The attribute use of that name, <code>null</code> if the type declares none.
   */
  @Nullable
  public SchemaAttributeInfo getAttribute (@NonNull final QName aName)
  {
    return attributes.findFirst (x -> x.name ().equals (aName));
  }
}
