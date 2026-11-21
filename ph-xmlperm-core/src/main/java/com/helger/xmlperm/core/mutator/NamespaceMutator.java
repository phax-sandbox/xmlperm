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
package com.helger.xmlperm.core.mutator;

import java.util.EnumSet;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Element;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;

/**
 * Mutator <code>namespace</code>: changes how the namespace of the target element is written,
 * without changing its expanded name - another prefix, the default namespace instead of a prefix or
 * a prefix instead of the default namespace, the declaration moved to the root element - and, as
 * the counterpart, moves the element into another namespace (the namespace URI with a trailing
 * slash, or <code>urn:xmlperm:other</code> for an element without namespace). The serialiser
 * declares the namespaces as needed, so the names of the other nodes keep their namespaces.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class NamespaceMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "namespace";

  /** The namespace of an element without one in the "other namespace" variant */
  public static final String OTHER_NAMESPACE = "urn:xmlperm:other";

  private static final String PREFIX_BASE = "ns";

  /**
   * Constructor
   */
  public NamespaceMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Writes the namespace of the target element differently, or moves it into another namespace",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> ());
  }

  /** @return A prefix that is not bound at the element. */
  @NonNull
  private static String _getUnusedPrefix (@NonNull final Element aElement)
  {
    int nIndex = 1;
    while (aElement.lookupNamespaceURI (PREFIX_BASE + nIndex) != null)
      nIndex++;
    return PREFIX_BASE + nIndex;
  }

  private static void _rename (@NonNull final Element aElement,
                               @Nullable final String sNamespaceUri,
                               @Nullable final String sPrefix)
  {
    final String sLocalName = aElement.getLocalName ();
    aElement.getOwnerDocument ()
            .renameNode (aElement, sNamespaceUri, sPrefix == null ? sLocalName : sPrefix + ":" + sLocalName);
  }

  private static void _moveDeclarationToRoot (@NonNull final Element aElement)
  {
    final Element aRoot = aElement.getOwnerDocument ().getDocumentElement ();
    final String sPrefix = aElement.getPrefix ();
    aRoot.setAttributeNS (XMLConstants.XMLNS_ATTRIBUTE_NS_URI,
                          XMLConstants.XMLNS_ATTRIBUTE + ":" + sPrefix,
                          aElement.getNamespaceURI ());
    // The declaration on the element itself is now redundant
    aElement.removeAttributeNS (XMLConstants.XMLNS_ATTRIBUTE_NS_URI, sPrefix);
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    final Element aElement = (Element) aTarget.getNode ();
    final String sNamespaceUri = aElement.getNamespaceURI ();
    final String sPrefix = aElement.getPrefix ();

    if (sNamespaceUri != null && !sNamespaceUri.isEmpty ())
    {
      final String sNewPrefix = _getUnusedPrefix (aElement);
      ret.add (IMutationVariant.of ("prefix '" + sNewPrefix + "'",
                                    t -> _rename ((Element) t.getNode (), sNamespaceUri, sNewPrefix)));
      if (sPrefix != null)
      {
        ret.add (IMutationVariant.of ("default namespace", t -> _rename ((Element) t.getNode (), sNamespaceUri, null)));
        // Declared on the root, unless the root binds the prefix differently
        final Element aRoot = aElement.getOwnerDocument ().getDocumentElement ();
        final String sRootBinding = aRoot.getAttributeNS (XMLConstants.XMLNS_ATTRIBUTE_NS_URI, sPrefix);
        if (aRoot != aElement && sRootBinding.isEmpty ())
          ret.add (IMutationVariant.of ("declaration on the root element",
                                        t -> _moveDeclarationToRoot ((Element) t.getNode ())));
      }
    }

    // The counterpart: another expanded name
    final String sOtherNamespaceUri = sNamespaceUri == null || sNamespaceUri.isEmpty () ? OTHER_NAMESPACE
                                                                                        : sNamespaceUri + "/";
    ret.add (IMutationVariant.of ("other namespace '" + sOtherNamespaceUri + "'",
                                  t -> _rename ((Element) t.getNode (),
                                                sOtherNamespaceUri,
                                                t.getNode ().getPrefix ())));
    return ret;
  }
}
