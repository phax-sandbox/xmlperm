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
import org.w3c.dom.CDATASection;
import org.w3c.dom.Node;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;

/**
 * Mutator <code>to-text</code>: turns CDATA sections into text nodes with the same content, so the
 * serialiser escapes the special characters instead. For a CDATA target the section is replaced,
 * for an element target all CDATA children are replaced.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class ToTextMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "to-text";

  /**
   * Constructor
   */
  public ToTextMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Turns a CDATA section or all CDATA sections of an element into text nodes",
           EnumSet.of (EMutationTargetType.ELEMENT, EMutationTargetType.CDATA),
           new CommonsArrayList <> ());
  }

  private static void _replace (@NonNull final CDATASection aCDATA)
  {
    aCDATA.getParentNode ().replaceChild (aCDATA.getOwnerDocument ().createTextNode (aCDATA.getData ()), aCDATA);
  }

  private static void _applyToElement (@NonNull final Node aElement)
  {
    Node aChild = aElement.getFirstChild ();
    while (aChild != null)
    {
      final Node aNext = aChild.getNextSibling ();
      if (aChild instanceof final CDATASection aCDATA)
        _replace (aCDATA);
      aChild = aNext;
    }
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    if (aTarget.getType () == EMutationTargetType.ELEMENT)
    {
      boolean bHasCDATA = false;
      for (Node aChild = aTarget.getNode ().getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
        if (aChild instanceof CDATASection)
          bHasCDATA = true;
      if (!bHasCDATA)
      {
        aCtx.error ("The " + aTarget.getDisplayName () + " contains no CDATA section");
        return ret;
      }
      ret.add (IMutationVariant.of ("to text", t -> _applyToElement (t.getNode ())));
    }
    else
      ret.add (IMutationVariant.of ("to text", t -> _replace ((CDATASection) t.getNode ())));
    return ret;
  }
}
