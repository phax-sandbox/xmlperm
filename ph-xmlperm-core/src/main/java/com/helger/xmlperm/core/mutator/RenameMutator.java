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

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Attr;
import org.w3c.dom.Node;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.core.XMLName;

/**
 * Mutator <code>rename</code>: changes the name and/or namespace of the target element or
 * attribute. One variant per new name, per new namespace, and one for <code>no-namespace</code>.
 * <p>
 * A new name is resolved like in XML: a prefix must be bound at the declaration, an unprefixed
 * element name is in the default namespace in scope at the declaration, an unprefixed attribute
 * name has no namespace. A new namespace keeps the qualified name; an unprefixed attribute gets
 * the prefix {@value #ATTRIBUTE_PREFIX}, because only unprefixed attributes have no namespace. The
 * serialiser adds the necessary namespace declarations.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class RenameMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "rename";
  /** The prefix used for an unprefixed attribute that is moved into a namespace */
  public static final String ATTRIBUTE_PREFIX = "ns0";

  private static final String PARAM_NAME = "name";
  private static final String PARAM_NAMESPACE = "namespace";
  private static final String PARAM_NO_NAMESPACE = "no-namespace";

  /**
   * Constructor
   */
  public RenameMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Changes the name and/or namespace of the target element or attribute",
           EnumSet.of (EMutationTargetType.ELEMENT, EMutationTargetType.ATTRIBUTE),
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_NAME,
                                                                     "Comma separated new qualified names"),
                                    MutatorParam.optionalRepeatable (PARAM_NAMESPACE,
                                                                     "New namespace URI, keeping the name. The key may be repeated"),
                                    MutatorParam.optional (PARAM_NO_NAMESPACE,
                                                           "'true' to remove the namespace, keeping the local name")));
  }

  private static void _rename (@NonNull final IMutationTarget aTarget, @NonNull final XMLName aName)
  {
    final Node aNode = aTarget.getNode ();
    aNode.getOwnerDocument ().renameNode (aNode, aName.namespaceURI (), aName.qname ());
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    final Boolean aNoNamespace = getBoolean (aCtx, PARAM_NO_NAMESPACE, false);
    if (aNoNamespace == null)
      return ret;
    final boolean bElement = aTarget.getType () == EMutationTargetType.ELEMENT;
    final Node aNode = aTarget.getNode ();
    final String sQName = aNode.getNodeName ();
    final String sLocalName = aNode.getLocalName ();

    final ICommonsList <XMLName> aNames = new CommonsArrayList <> ();
    for (final String sName : aCtx.getParameters ().getAllSplit (PARAM_NAME, ",", true))
    {
      final XMLName aName = XMLName.resolve (sName, aCtx.getNamespaceContext (), bElement, aCtx::error);
      if (aName == null)
        return ret;
      aNames.add (aName);
    }
    for (final String sNamespace : aCtx.getParameters ().getAll (PARAM_NAMESPACE))
    {
      if (sNamespace.isEmpty ())
      {
        aCtx.error ("The key '" + PARAM_NAMESPACE + "' may not be empty. Use '" + PARAM_NO_NAMESPACE + "' instead");
        return ret;
      }
      final String sNewQName = bElement || sQName.indexOf (':') >= 0 ? sQName : ATTRIBUTE_PREFIX + ":" + sQName;
      aNames.add (new XMLName (sNamespace, sNewQName));
    }
    if (aNoNamespace.booleanValue ())
      aNames.add (new XMLName (null, sLocalName));
    if (aNames.isEmpty ())
    {
      aCtx.error ("At least one of the keys '" + PARAM_NAME + "', '" + PARAM_NAMESPACE + "' and '" +
                  PARAM_NO_NAMESPACE + "' is required");
      return ret;
    }

    for (final XMLName aName : aNames)
    {
      if (!bElement)
      {
        // Renaming to the name of another existing attribute would fail
        final Attr aExisting = aTarget.getOwnerElement ().getAttributeNodeNS (aName.namespaceURI (), aName.getLocalName ());
        if (aExisting != null && aExisting != aNode)
        {
          aCtx.error ("The " + aTarget.getDisplayName () + " cannot be renamed to '" + aName.qname () +
                      "', because that attribute already exists");
          return ret;
        }
      }
      final String sVariantName = "rename to " +
                                  aName.qname () +
                                  (aName.namespaceURI () == null ? " (no namespace)" : " {" + aName.namespaceURI () + "}");
      ret.add (IMutationVariant.of (sVariantName, t -> _rename (t, aName)));
    }
    return ret;
  }
}
