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
import org.w3c.dom.Attr;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.core.XMLPermDOMHelper;

/**
 * Mutator <code>empty</code>: removes all child nodes of an element, or sets the character content
 * of an attribute, text node, CDATA section or comment to the empty string. With
 * <code>remove-attributes</code> the attributes of an element are removed as well (namespace
 * declarations are kept). Note that the serialiser writes nothing for an empty CDATA section.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class EmptyMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "empty";

  private static final String PARAM_REMOVE_ATTRIBUTES = "remove-attributes";

  /**
   * Constructor
   */
  public EmptyMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Removes all content of an element, or empties an attribute value, text node, CDATA section or comment",
           EnumSet.allOf (EMutationTargetType.class),
           new CommonsArrayList <> (MutatorParam.optional (PARAM_REMOVE_ATTRIBUTES,
                                                           "Elements only: 'true' to remove the attributes as well. Default is 'false'")));
  }

  private static void _emptyElement (@NonNull final Element aElement, final boolean bRemoveAttributes)
  {
    while (aElement.getFirstChild () != null)
      aElement.removeChild (aElement.getFirstChild ());
    if (bRemoveAttributes)
    {
      final NamedNodeMap aAttrs = aElement.getAttributes ();
      for (int i = aAttrs.getLength () - 1; i >= 0; --i)
      {
        final Attr aAttr = (Attr) aAttrs.item (i);
        if (!XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals (aAttr.getNamespaceURI ()))
          aElement.removeAttributeNode (aAttr);
      }
    }
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    final Boolean aRemoveAttributes = getBoolean (aCtx, PARAM_REMOVE_ATTRIBUTES, false);
    if (aRemoveAttributes == null)
      return ret;
    if (aTarget.getType () == EMutationTargetType.ELEMENT)
    {
      final boolean bRemoveAttributes = aRemoveAttributes.booleanValue ();
      ret.add (IMutationVariant.of (bRemoveAttributes ? "empty with attributes" : "empty",
                                    t -> _emptyElement ((Element) t.getNode (), bRemoveAttributes)));
    }
    else
    {
      if (aRemoveAttributes.booleanValue ())
      {
        aCtx.error ("The key '" + PARAM_REMOVE_ATTRIBUTES + "' can only be used for elements");
        return ret;
      }
      ret.add (IMutationVariant.of ("empty", t -> XMLPermDOMHelper.setCharacterContent (t, "")));
    }
    return ret;
  }
}
