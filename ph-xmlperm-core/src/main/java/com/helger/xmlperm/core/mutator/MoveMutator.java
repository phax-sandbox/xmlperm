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
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Element;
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
import com.helger.xmlperm.core.XmlPermDomHelper;

/**
 * Mutator <code>move</code>: moves the target element to another position among its sibling
 * elements. The element is moved together with its unit (the whitespace, comments and processing
 * instructions directly before it, see {@link XmlPermDomHelper#getUnit(Element)}).
 * <p>
 * Positions: <code>first</code> (before the first sibling element), <code>last</code> (after the
 * last sibling element), <code>before-previous</code> (swap with the previous sibling element) and
 * <code>after-next</code> (swap with the next sibling element). Without the
 * <code>position</code> key all positions that change the document are used; an explicitly
 * requested position that does not change the document is an error.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class MoveMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "move";

  private static final String PARAM_POSITION = "position";

  private static final String POS_FIRST = "first";
  private static final String POS_LAST = "last";
  private static final String POS_BEFORE_PREVIOUS = "before-previous";
  private static final String POS_AFTER_NEXT = "after-next";
  private static final ICommonsList <String> ALL_POSITIONS = new CommonsArrayList <> (POS_FIRST,
                                                                                      POS_LAST,
                                                                                      POS_BEFORE_PREVIOUS,
                                                                                      POS_AFTER_NEXT);

  /**
   * Constructor
   */
  public MoveMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Moves the target element to another position among its sibling elements",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_POSITION,
                                                                     "Comma separated positions: first, last, before-previous, after-next. Default is all applicable")));
  }

  private static boolean _isApplicable (@NonNull final String sPos, final int nIndex, final int nCount)
  {
    return switch (sPos)
    {
      case POS_FIRST, POS_BEFORE_PREVIOUS -> nIndex > 0;
      case POS_LAST, POS_AFTER_NEXT -> nIndex < nCount - 1;
      default -> false;
    };
  }

  private static void _move (@NonNull final Element aElement, @NonNull final String sPos)
  {
    final Node aParent = aElement.getParentNode ();
    final ICommonsList <Element> aSiblings = XmlPermDomHelper.getChildElements (aParent);
    final int nIndex = aSiblings.indexOf (aElement);

    // Determine the reference node before anything is detached
    @Nullable
    final Node aRef = switch (sPos)
    {
      case POS_FIRST -> XmlPermDomHelper.getUnit (aSiblings.getFirstOrNull ()).getFirstOrNull ();
      case POS_LAST -> aSiblings.getLastOrNull ().getNextSibling ();
      case POS_BEFORE_PREVIOUS -> XmlPermDomHelper.getUnit (aSiblings.get (nIndex - 1)).getFirstOrNull ();
      default -> aSiblings.get (nIndex + 1).getNextSibling ();
    };
    final ICommonsList <Node> aUnit = XmlPermDomHelper.getUnit (aElement);
    for (final Node aNode : aUnit)
      aParent.removeChild (aNode);
    for (final Node aNode : aUnit)
      aParent.insertBefore (aNode, aRef);
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    final boolean bExplicit = aCtx.getParameters ().has (PARAM_POSITION);
    final ICommonsList <String> aPositions = getKeywords (aCtx, PARAM_POSITION, ALL_POSITIONS, ALL_POSITIONS);
    if (aPositions == null)
      return ret;

    final Element aElement = (Element) aTarget.getNode ();
    final ICommonsList <Element> aSiblings = XmlPermDomHelper.getChildElements (aElement.getParentNode ());
    final int nIndex = aSiblings.indexOf (aElement);
    for (final String sPos : aPositions)
    {
      if (_isApplicable (sPos, nIndex, aSiblings.size ()))
        ret.add (IMutationVariant.of ("move " + sPos, t -> _move ((Element) t.getNode (), sPos)));
      else
        if (bExplicit)
        {
          aCtx.error ("The position '" + sPos + "' does not change the position of " + aTarget.getDisplayName ());
          return ret;
        }
    }
    if (ret.isEmpty ())
      aCtx.error ("The " + aTarget.getDisplayName () + " has no sibling elements and cannot be moved");
    return ret;
  }
}
