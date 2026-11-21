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
import org.w3c.dom.Element;

import com.helger.annotation.concurrent.Immutable;

/**
 * The order in which the attributes of an element are written, if not the order of the DOM (which
 * sorts them by name). Set by the mutator <code>attribute-order</code> as user data of the element;
 * the document is marked, so that the serialiser only looks for it in documents that use it.
 *
 * @author Philip Helger
 */
@Immutable
public final class XmlPermAttributeOrder
{
  private static final String USER_DATA_KEY = "xmlperm.attributeorder";

  private XmlPermAttributeOrder ()
  {}

  /**
   * Set the attribute order of an element.
   *
   * @param aElement
   *        The element. May not be <code>null</code>.
   * @param aOrder
   *        The indices of the attributes in {@link Element#getAttributes()} in the order to write.
   *        Must be a permutation of all indices. May not be <code>null</code>.
   */
  public static void setOnElement (@NonNull final Element aElement, final int @NonNull [] aOrder)
  {
    aElement.setUserData (USER_DATA_KEY, aOrder.clone (), null);
    aElement.getOwnerDocument ().setUserData (USER_DATA_KEY, Boolean.TRUE, null);
  }

  /**
   * @param aDoc
   *        The document. May not be <code>null</code>.
   * @return <code>true</code> if an element of the document has an attribute order.
   */
  public static boolean isUsed (@NonNull final Document aDoc)
  {
    return aDoc.getUserData (USER_DATA_KEY) != null;
  }

  /**
   * @param aElement
   *        The element. May not be <code>null</code>.
   * @return The attribute order of the element, <code>null</code> for the DOM order.
   */
  public static int @Nullable [] getOfElement (@NonNull final Element aElement)
  {
    return aElement.getUserData (USER_DATA_KEY) instanceof final int [] aOrder ? aOrder : null;
  }
}
