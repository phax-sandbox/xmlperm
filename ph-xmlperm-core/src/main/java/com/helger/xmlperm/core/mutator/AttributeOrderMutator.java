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

import java.util.Arrays;
import java.util.EnumSet;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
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
import com.helger.xmlperm.core.XmlPermAttributeOrder;

/**
 * Mutator <code>attribute-order</code>: writes the attributes of the target element in reverse and
 * in a random order. The order of attributes has no meaning in XML, so the document stays the same
 * for every XML processor; it tests consumers, signatures and comparisons that depend on the order.
 * Namespace declarations keep their place.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class AttributeOrderMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "attribute-order";

  /**
   * Constructor
   */
  public AttributeOrderMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Writes the attributes of the target element in reverse and in a random order",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> ());
  }

  private static boolean _isIdentity (final int @NonNull [] aOrder)
  {
    for (int i = 0; i < aOrder.length; ++i)
      if (aOrder[i] != i)
        return false;
    return true;
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    final NamedNodeMap aAttrs = aTarget.getNode ().getAttributes ();
    final int nAttrs = aAttrs.getLength ();
    // Only the attributes that are no namespace declarations are reordered
    final ICommonsList <Integer> aIndices = new CommonsArrayList <> ();
    for (int i = 0; i < nAttrs; ++i)
      if (!XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals (aAttrs.item (i).getNamespaceURI ()))
        aIndices.add (Integer.valueOf (i));
    if (aIndices.size () < 2)
    {
      aCtx.error ("The " + aTarget.getDisplayName () + " needs at least 2 attributes to change their order");
      return ret;
    }

    final int [] aReverse = new int [nAttrs];
    for (int i = 0; i < nAttrs; ++i)
      aReverse[i] = nAttrs - 1 - i;
    ret.add (IMutationVariant.of ("reverse",
                                  t -> XmlPermAttributeOrder.setOnElement ((Element) t.getNode (), aReverse)));

    // A random order that is neither the original nor the reverse one, if there is one
    if (aIndices.size () > 2)
    {
      int [] aRandom;
      int nTries = 0;
      do
      {
        aRandom = new int [nAttrs];
        for (int i = 0; i < nAttrs; ++i)
          aRandom[i] = i;
        for (int i = nAttrs - 1; i > 0; --i)
        {
          final int k = aCtx.getRandom ().nextInt (i + 1);
          final int n = aRandom[i];
          aRandom[i] = aRandom[k];
          aRandom[k] = n;
        }
        nTries++;
      } while (nTries < 100 && (_isIdentity (aRandom) || Arrays.equals (aRandom, aReverse)));
      final int [] aFinal = aRandom;
      ret.add (IMutationVariant.of ("random",
                                    t -> XmlPermAttributeOrder.setOnElement ((Element) t.getNode (), aFinal)));
    }
    return ret;
  }

}
