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
import org.w3c.dom.Text;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.core.XmlPermCharRefs;
import com.helger.xmlperm.core.XmlPermDomHelper;

/**
 * Mutator <code>char-ref</code>: writes every character of the text of an element, of a text node
 * or of an attribute value as decimal and as hexadecimal character reference. The content stays the
 * same for every XML processor, so the XML Schema verdict does not change.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class CharRefMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "char-ref";

  /**
   * Constructor
   */
  public CharRefMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Writes the characters of a text or attribute value as decimal and hexadecimal character references",
           EnumSet.of (EMutationTargetType.ELEMENT, EMutationTargetType.TEXT, EMutationTargetType.ATTRIBUTE),
           new CommonsArrayList <> ());
  }

  private static void _mark (@NonNull final IMutationTarget aTarget, @NonNull final String sMode)
  {
    final Node aNode = aTarget.getNode ();
    if (aTarget.getType () == EMutationTargetType.ELEMENT)
    {
      for (Node aChild = aNode.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
        if (aChild instanceof Text && !(aChild instanceof CDATASection) && !XmlPermDomHelper.isWhitespaceText (aChild))
          XmlPermCharRefs.setOnNode (aChild, sMode);
    }
    else
      XmlPermCharRefs.setOnNode (aNode, sMode);
  }

  private static boolean _hasText (@NonNull final Node aElement)
  {
    for (Node aChild = aElement.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild instanceof Text && !(aChild instanceof CDATASection) && !XmlPermDomHelper.isWhitespaceText (aChild))
        return true;
    return false;
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    if (aTarget.getType () == EMutationTargetType.ELEMENT && !_hasText (aTarget.getNode ()))
    {
      aCtx.error ("The " + aTarget.getDisplayName () + " contains no text node that is not only whitespace");
      return ret;
    }
    for (final String sMode : new String [] { XmlPermCharRefs.MODE_DECIMAL, XmlPermCharRefs.MODE_HEX })
      ret.add (IMutationVariant.of (sMode, t -> _mark (t, sMode)));
    return ret;
  }
}
