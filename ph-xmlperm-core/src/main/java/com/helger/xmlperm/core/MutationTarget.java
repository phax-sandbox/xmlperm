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
import org.w3c.dom.Attr;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationTarget;

/**
 * Default implementation of {@link IMutationTarget}.
 *
 * @author Philip Helger
 */
@Immutable
public final class MutationTarget implements IMutationTarget
{
  private final EMutationTargetType m_eType;
  private final Node m_aNode;
  private final Element m_aOwnerElement;
  private final String m_sAttrNamespaceUri;
  private final String m_sAttrQName;

  private MutationTarget (@NonNull final EMutationTargetType eType,
                          @Nullable final Node aNode,
                          @Nullable final Element aOwnerElement,
                          @Nullable final String sAttrNamespaceUri,
                          @Nullable final String sAttrQName)
  {
    m_eType = eType;
    m_aNode = aNode;
    m_aOwnerElement = aOwnerElement;
    m_sAttrNamespaceUri = sAttrNamespaceUri;
    m_sAttrQName = sAttrQName;
  }

  @NonNull
  public EMutationTargetType getType ()
  {
    return m_eType;
  }

  @Nullable
  public Node getNode ()
  {
    return m_aNode;
  }

  @Nullable
  public Element getOwnerElement ()
  {
    return m_aOwnerElement;
  }

  @Nullable
  public String getAttributeNamespaceUri ()
  {
    return m_sAttrNamespaceUri;
  }

  @Nullable
  public String getAttributeQName ()
  {
    return m_sAttrQName;
  }

  /**
   * @return For attribute targets the local name of the attribute, <code>null</code> otherwise.
   */
  @Nullable
  public String getAttributeLocalName ()
  {
    if (m_sAttrQName == null)
      return null;
    final int nColon = m_sAttrQName.indexOf (':');
    return nColon < 0 ? m_sAttrQName : m_sAttrQName.substring (nColon + 1);
  }

  @NonNull
  @Nonempty
  public String getDisplayName ()
  {
    return switch (m_eType)
    {
      case ELEMENT -> "element '" + m_aNode.getNodeName () + "'";
      case ATTRIBUTE -> "attribute '" + m_sAttrQName + "' of element '" + m_aOwnerElement.getNodeName () + "'";
      case TEXT -> "text node";
      case CDATA -> "CDATA section";
      case COMMENT -> "comment";
    };
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("Type", m_eType)
                                       .append ("Node", m_aNode)
                                       .appendIfNotNull ("OwnerElement", m_aOwnerElement)
                                       .appendIfNotNull ("AttrNamespaceUri", m_sAttrNamespaceUri)
                                       .appendIfNotNull ("AttrQName", m_sAttrQName)
                                       .getToString ();
  }

  /**
   * Create a target for an existing node.
   *
   * @param aNode
   *        The node. May not be <code>null</code>. Must be an element, attribute, text node, CDATA
   *        section or comment.
   * @return The new target. Never <code>null</code>.
   * @throws IllegalArgumentException
   *         if the node is of an unsupported kind
   */
  @NonNull
  public static MutationTarget createForNode (@NonNull final Node aNode)
  {
    ValueEnforcer.notNull (aNode, "Node");
    final EMutationTargetType eType = EMutationTargetType.getFromNodeOrNull (aNode);
    if (eType == null)
      throw new IllegalArgumentException ("Unsupported node type " + aNode.getNodeType ());
    if (aNode instanceof final Attr aAttr)
      return new MutationTarget (eType, aAttr, aAttr.getOwnerElement (), aAttr.getNamespaceURI (), aAttr.getName ());
    return new MutationTarget (eType, aNode, null, null, null);
  }

  /**
   * Create a target for an attribute that may or may not exist.
   *
   * @param aOwnerElement
   *        The element owning the attribute. May not be <code>null</code>.
   * @param sNamespaceUri
   *        The namespace URI of the attribute. May be <code>null</code>.
   * @param sQName
   *        The qualified name of the attribute. May neither be <code>null</code> nor empty.
   * @return The new target. Never <code>null</code>.
   */
  @NonNull
  public static MutationTarget createForAttribute (@NonNull final Element aOwnerElement,
                                                   @Nullable final String sNamespaceUri,
                                                   @NonNull @Nonempty final String sQName)
  {
    ValueEnforcer.notNull (aOwnerElement, "OwnerElement");
    ValueEnforcer.notEmpty (sQName, "QName");
    final int nColon = sQName.indexOf (':');
    final String sLocalName = nColon < 0 ? sQName : sQName.substring (nColon + 1);
    final Attr aAttr = aOwnerElement.getAttributeNodeNS (sNamespaceUri, sLocalName);
    // Use the prefix of an existing attribute, as it may differ from the declaration
    return new MutationTarget (EMutationTargetType.ATTRIBUTE,
                               aAttr,
                               aOwnerElement,
                               sNamespaceUri,
                               aAttr != null ? aAttr.getName () : sQName);
  }
}
