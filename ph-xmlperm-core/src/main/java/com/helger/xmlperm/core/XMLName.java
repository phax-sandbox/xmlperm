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

import java.util.function.Consumer;

import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.base.string.StringHelper;
import com.helger.base.string.XmlNameChars;

/**
 * A resolved XML name: namespace URI plus qualified name, as needed by
 * {@link org.w3c.dom.Document#createElementNS(String, String)} and
 * {@link org.w3c.dom.Document#renameNode(org.w3c.dom.Node, String, String)}.
 *
 * @param namespaceURI
 *        The namespace URI. <code>null</code> for no namespace.
 * @param qname
 *        The qualified name. Never <code>null</code> nor empty.
 * @author Philip Helger
 */
public record XMLName (@Nullable String namespaceURI, @NonNull @Nonempty String qname)
{
  /**
   * @return The local name, which is the qualified name without the prefix. Never
   *         <code>null</code>.
   */
  @NonNull
  @Nonempty
  public String getLocalName ()
  {
    final int nColon = qname.indexOf (':');
    return nColon < 0 ? qname : qname.substring (nColon + 1);
  }

  private static boolean _isQName (@NonNull final String sQName)
  {
    final int nColon = sQName.indexOf (':');
    if (nColon < 0)
      return XmlNameChars.isNCName (sQName);
    return XmlNameChars.isNCName (sQName.substring (0, nColon)) && XmlNameChars.isNCName (sQName.substring (nColon + 1));
  }

  /**
   * Resolve a qualified name from a declaration parameter, following the XML rules: a prefix is
   * resolved against the namespace bindings in scope at the declaration. An unprefixed element name
   * is in the default namespace in scope, an unprefixed attribute name is in no namespace.
   *
   * @param sQName
   *        The qualified name to resolve. May be <code>null</code>.
   * @param aNSCtx
   *        The namespace context of the declaration. May not be <code>null</code>.
   * @param bElement
   *        <code>true</code> for an element name, <code>false</code> for an attribute name.
   * @param aErrorHandler
   *        Receives the error text if the name is invalid or the prefix is not bound. May not be
   *        <code>null</code>.
   * @return The resolved name or <code>null</code> in case of an error.
   */
  @Nullable
  public static XMLName resolve (@Nullable final String sQName,
                                 @NonNull final NamespaceContext aNSCtx,
                                 final boolean bElement,
                                 @NonNull final Consumer <String> aErrorHandler)
  {
    if (StringHelper.isEmpty (sQName) || !_isQName (sQName))
    {
      aErrorHandler.accept ("'" + sQName + "' is not a valid XML name");
      return null;
    }
    final int nColon = sQName.indexOf (':');
    if (nColon < 0)
    {
      if (!bElement)
        return new XMLName (null, sQName);
      final String sDefaultNS = aNSCtx.getNamespaceURI (XMLConstants.DEFAULT_NS_PREFIX);
      return new XMLName (StringHelper.isEmpty (sDefaultNS) ? null : sDefaultNS, sQName);
    }
    final String sPrefix = sQName.substring (0, nColon);
    if (XMLConstants.XML_NS_PREFIX.equals (sPrefix))
      return new XMLName (XMLConstants.XML_NS_URI, sQName);
    final String sNSURI = aNSCtx.getNamespaceURI (sPrefix);
    if (StringHelper.isEmpty (sNSURI))
    {
      aErrorHandler.accept ("The namespace prefix '" + sPrefix + "' of name '" + sQName + "' is not bound");
      return null;
    }
    return new XMLName (sNSURI, sQName);
  }
}
