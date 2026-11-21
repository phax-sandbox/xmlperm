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
import javax.xml.namespace.QName;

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
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.api.SchemaElementInfo;
import com.helger.xmlperm.core.XmlName;
import com.helger.xmlperm.core.XmlPermDomHelper;

/**
 * Mutator <code>xsi-type</code>: sets <code>xsi:type</code> on the target element - to each type of
 * the key <code>types</code> (qualified names resolved with the namespaces in scope at the
 * declaration; without them the types of the schema type hierarchy: derived types, and base and
 * abstract types, which are known to be invalid) and to an unknown type - and removes an existing
 * <code>xsi:type</code>. Prefixes of
 * the type names are declared on the element if needed. The unknown type is known to be invalid for
 * an element the schema declares.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class XsiTypeMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "xsi-type";

  /** The namespace of the unknown type */
  public static final String UNKNOWN_TYPE_NAMESPACE = "urn:xmlperm:unknown";
  /** The local name of the unknown type */
  public static final String UNKNOWN_TYPE_NAME = "UnknownType";

  private static final String PARAM_TYPES = "types";
  private static final String ATTR_TYPE = "type";

  /**
   * Constructor
   */
  public XsiTypeMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Sets xsi:type to given types and to an unknown type, and removes an existing xsi:type",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_TYPES,
                                                                     "Comma separated qualified type names, e.g. xs:string or cac:PartyType")));
  }

  private static void _setType (@NonNull final Element aElement, @Nullable final String sNamespaceUri, @NonNull final String sLocalName)
  {
    final String sValue;
    if (sNamespaceUri == null)
      sValue = sLocalName;
    else
      sValue = XmlPermDomHelper.getOrDeclarePrefix (aElement, sNamespaceUri, "t") + ":" + sLocalName;
    final String sXsiPrefix = XmlPermDomHelper.getOrDeclarePrefix (aElement, XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI, "xsi");
    aElement.setAttributeNS (XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI, sXsiPrefix + ":" + ATTR_TYPE, sValue);
  }

  @Nullable
  private static String _getNamespaceUri (@NonNull final QName aName)
  {
    return aName.getNamespaceURI ().isEmpty () ? null : aName.getNamespaceURI ();
  }

  @NonNull
  private static String _getDisplayName (@NonNull final QName aName)
  {
    return aName.getNamespaceURI ().isEmpty () ? aName.getLocalPart () : "{" + aName.getNamespaceURI () + "}" + aName.getLocalPart ();
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    final Element aElement = (Element) aTarget.getNode ();
    for (final String sType : aCtx.getParameters ().getAllSplit (PARAM_TYPES, ",", true))
    {
      final XmlName aName = XmlName.resolve (sType, aCtx.getNamespaceContext (), true, aCtx::error);
      if (aName == null)
        return ret;
      // An unprefixed type name refers to the default namespace in scope at the element
      if (aName.namespaceUri () == null && aElement.lookupNamespaceURI (null) != null)
      {
        aCtx.error ("The type '" + sType + "' has no namespace, which cannot be written at " + aTarget.getDisplayName () +
                    " because a default namespace is in scope there");
        return ret;
      }
      final String sNamespaceUri = aName.namespaceUri ();
      final String sLocalName = aName.getLocalName ();
      ret.add (IMutationVariant.of ("type '" + sType + "'", t -> _setType ((Element) t.getNode (), sNamespaceUri, sLocalName)));
    }

    // Without given types, the candidates of the schema type hierarchy
    final SchemaElementInfo aSchema = aCtx.getSchemaElementInfo (aTarget);
    if (!aCtx.getParameters ().has (PARAM_TYPES) && aSchema != null)
    {
      for (final QName aType : aSchema.derivedTypes ())
        ret.add (IMutationVariant.of ("derived type " + _getDisplayName (aType),
                                      t -> _setType ((Element) t.getNode (), _getNamespaceUri (aType), aType.getLocalPart ())));
      // Base types and abstract types are never allowed
      for (final QName aType : aSchema.forbiddenTypes ())
        ret.add (IMutationVariant.of ("forbidden type " + _getDisplayName (aType),
                                      true,
                                      t -> _setType ((Element) t.getNode (), _getNamespaceUri (aType), aType.getLocalPart ())));
    }

    final boolean bDeclared = aSchema != null;
    ret.add (IMutationVariant.of ("unknown type",
                                  bDeclared,
                                  t -> _setType ((Element) t.getNode (), UNKNOWN_TYPE_NAMESPACE, UNKNOWN_TYPE_NAME)));
    if (aElement.hasAttributeNS (XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI, ATTR_TYPE))
      ret.add (IMutationVariant.of ("xsi:type removed",
                                    t -> ((Element) t.getNode ()).removeAttributeNS (XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI,
                                                                                     ATTR_TYPE)));
    return ret;
  }
}
