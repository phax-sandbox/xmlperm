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
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationTarget;

/**
 * The position of a target inside a document, independent of a concrete DOM instance. It is
 * determined in the original document and resolves the equivalent target in a deep copy of that
 * document. The position is stored as the list of child indices from the document node down to the
 * target node (or to the owner element for attributes).
 *
 * @author Philip Helger
 */
@Immutable
public final class TargetLocator
{
  private final EMutationTargetType m_eType;
  private final int [] m_aPath;
  private final String m_sAttrNamespaceUri;
  private final String m_sAttrQName;

  private TargetLocator (@NonNull final EMutationTargetType eType,
                         final int @NonNull [] aPath,
                         @Nullable final String sAttrNamespaceUri,
                         @Nullable final String sAttrQName)
  {
    m_eType = eType;
    m_aPath = aPath;
    m_sAttrNamespaceUri = sAttrNamespaceUri;
    m_sAttrQName = sAttrQName;
  }

  /**
   * @return The child index path of a node from the document node.
   */
  static int @NonNull [] getPath (@NonNull final Node aNode)
  {
    int nDepth = 0;
    for (Node aCur = aNode; aCur.getParentNode () != null; aCur = aCur.getParentNode ())
      nDepth++;

    final int [] ret = new int [nDepth];
    Node aCur = aNode;
    for (int i = nDepth - 1; i >= 0; --i)
    {
      int nIndex = 0;
      for (Node aPrev = aCur.getPreviousSibling (); aPrev != null; aPrev = aPrev.getPreviousSibling ())
        nIndex++;
      ret[i] = nIndex;
      aCur = aCur.getParentNode ();
    }
    return ret;
  }

  /**
   * @return The node of a child index path in a document.
   * @throws IllegalStateException
   *         if the path does not exist
   */
  @NonNull
  static Node resolvePath (@NonNull final Document aDoc, final int @NonNull [] aPath)
  {
    Node aCur = aDoc;
    for (final int nIndex : aPath)
    {
      aCur = aCur.getChildNodes ().item (nIndex);
      if (aCur == null)
        throw new IllegalStateException ("Failed to resolve target in the document copy");
    }
    return aCur;
  }

  /**
   * Resolve the target in the passed document.
   *
   * @param aDoc
   *        A deep copy of the document the locator was created from. May not be <code>null</code>.
   * @return The target in the passed document. Never <code>null</code>.
   * @throws IllegalStateException
   *         if the document has a different structure
   */
  @NonNull
  public MutationTarget resolve (@NonNull final Document aDoc)
  {
    final Node aCur = resolvePath (aDoc, m_aPath);
    if (m_eType == EMutationTargetType.ATTRIBUTE)
      return MutationTarget.createForAttribute ((Element) aCur, m_sAttrNamespaceUri, m_sAttrQName);
    return MutationTarget.createForNode (aCur);
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("Type", m_eType)
                                       .append ("Path", m_aPath)
                                       .appendIfNotNull ("AttrNamespaceUri", m_sAttrNamespaceUri)
                                       .appendIfNotNull ("AttrQName", m_sAttrQName)
                                       .getToString ();
  }

  /**
   * Create a locator for an existing target.
   *
   * @param aTarget
   *        The target in the original document. May not be <code>null</code>.
   * @return The new locator. Never <code>null</code>.
   */
  @NonNull
  public static TargetLocator create (@NonNull final IMutationTarget aTarget)
  {
    if (aTarget.getType () == EMutationTargetType.ATTRIBUTE)
      return new TargetLocator (EMutationTargetType.ATTRIBUTE,
                                getPath (aTarget.getOwnerElement ()),
                                aTarget.getAttributeNamespaceUri (),
                                aTarget.getAttributeQName ());
    return new TargetLocator (aTarget.getType (), getPath (aTarget.getNode ()), null, null);
  }
}
