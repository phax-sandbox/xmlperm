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
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.Immutable;

/**
 * Marks text nodes and attributes whose characters are written as character references, set by the
 * mutator <code>char-ref</code> as user data of the node. The document is marked, so that the
 * serialiser only looks for it in documents that use it.
 *
 * @author Philip Helger
 */
@Immutable
public final class XmlPermCharRefs
{
  /** Decimal character references, e.g. <code>&amp;#65;</code> */
  public static final String MODE_DECIMAL = "decimal";
  /** Hexadecimal character references, e.g. <code>&amp;#x41;</code> */
  public static final String MODE_HEX = "hex";

  private static final String USER_DATA_KEY = "xmlperm.charrefs";

  private XmlPermCharRefs ()
  {}

  /**
   * @param aNode
   *        A text node or an attribute. May not be <code>null</code>.
   * @param sMode
   *        {@link #MODE_DECIMAL} or {@link #MODE_HEX}. May not be <code>null</code>.
   */
  public static void setOnNode (@NonNull final Node aNode, @NonNull final String sMode)
  {
    aNode.setUserData (USER_DATA_KEY, sMode, null);
    final Document aDoc = aNode.getOwnerDocument ();
    aDoc.setUserData (USER_DATA_KEY, Boolean.TRUE, null);
  }

  /**
   * @param aDoc
   *        The document. May not be <code>null</code>.
   * @return <code>true</code> if a node of the document is marked.
   */
  public static boolean isUsed (@NonNull final Document aDoc)
  {
    return aDoc.getUserData (USER_DATA_KEY) != null;
  }

  /**
   * @param aNode
   *        The node. May not be <code>null</code>.
   * @return The mode of the node, <code>null</code> if not marked.
   */
  @Nullable
  public static String getOfNode (@NonNull final Node aNode)
  {
    return aNode.getUserData (USER_DATA_KEY) instanceof final String sMode ? sMode : null;
  }
}
