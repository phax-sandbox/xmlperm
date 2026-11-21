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

import java.util.List;

import javax.xml.namespace.QName;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * The schema types of the nodes of one analysed document, as created by
 * {@link ISchemaTypeSource#assess(String, java.util.function.Consumer)}.
 *
 * @author Philip Helger
 */
@FunctionalInterface
public interface ISchemaTypeLookup
{
  /**
   * Get the simple type that governs the character content of an element or attribute.
   *
   * @param aElementPath
   *        The 0-based positions among the element children from the document node down to the
   *        element (the document element is <code>[0]</code>). May not be <code>null</code>.
   * @param aAttribute
   *        The name of the attribute of that element, <code>null</code> for the element itself.
   * @return <code>null</code> if the schema assigns no simple type (e.g. element-only content, or a
   *         node not assessed).
   */
  @Nullable
  SchemaTypeInfo getTypeInfo (@NonNull List <Integer> aElementPath, @Nullable QName aAttribute);

  /**
   * Get what the schema says about an element: occurrence, declaration and attribute uses.
   *
   * @param aElementPath
   *        The 0-based positions among the element children from the document node down to the
   *        element. May not be <code>null</code>.
   * @return <code>null</code> if unknown. The default implementation knows nothing.
   */
  @Nullable
  default SchemaElementInfo getElementInfo (@NonNull final List <Integer> aElementPath)
  {
    return null;
  }
}
