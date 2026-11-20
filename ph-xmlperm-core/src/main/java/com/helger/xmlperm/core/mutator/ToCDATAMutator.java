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
import com.helger.xmlperm.core.XMLPermDOMHelper;

/**
 * Mutator <code>to-cdata</code>: turns text into a CDATA section with the same content. For a
 * text node target the node is replaced. For an element target (without child elements) all text
 * and CDATA children are replaced by one CDATA section with the whole text content. A content
 * containing <code>]]&gt;</code> is written as two adjacent CDATA sections by the serialiser.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class ToCDATAMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "to-cdata";

  /**
   * Constructor
   */
  public ToCDATAMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Turns a text node or the text content of an element into a CDATA section",
           EnumSet.of (EMutationTargetType.ELEMENT, EMutationTargetType.TEXT),
           new CommonsArrayList <> ());
  }

  private static void _applyToElement (@NonNull final Node aElement)
  {
    final ICommonsList <Node> aTexts = new CommonsArrayList <> ();
    final StringBuilder aSB = new StringBuilder ();
    for (Node aChild = aElement.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild instanceof final Text aText)
      {
        aTexts.add (aChild);
        aSB.append (aText.getData ());
      }
    aElement.insertBefore (aElement.getOwnerDocument ().createCDATASection (aSB.toString ()), aTexts.getFirstOrNull ());
    for (final Node aText : aTexts)
      aElement.removeChild (aText);
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    if (aTarget.getType () == EMutationTargetType.ELEMENT)
    {
      final Node aElement = aTarget.getNode ();
      if (XMLPermDOMHelper.hasChildElements (aElement))
      {
        aCtx.error ("The mutator '" + NAME + "' requires an element without child elements");
        return ret;
      }
      boolean bHasText = false;
      for (Node aChild = aElement.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
        if (aChild instanceof Text && !(aChild instanceof CDATASection))
          bHasText = true;
      if (!bHasText)
      {
        aCtx.error ("The " + aTarget.getDisplayName () + " contains no text node");
        return ret;
      }
      ret.add (IMutationVariant.of ("to CDATA", t -> _applyToElement (t.getNode ())));
    }
    else
    {
      ret.add (IMutationVariant.of ("to CDATA", t -> {
        final Node aText = t.getNode ();
        aText.getParentNode ()
             .replaceChild (aText.getOwnerDocument ().createCDATASection (((Text) aText).getData ()), aText);
      }));
    }
    return ret;
  }
}
