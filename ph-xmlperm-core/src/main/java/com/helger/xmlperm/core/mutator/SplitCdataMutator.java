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
import com.helger.xmlperm.api.MutatorParam;

/**
 * Mutator <code>split-cdata</code>: splits a CDATA section into two adjacent CDATA sections. The
 * content stays the same, only its representation changes. The target is a CDATA section or an
 * element with exactly one CDATA child. One variant per split position.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class SplitCdataMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "split-cdata";

  private static final String PARAM_AT = "at";

  /**
   * Constructor
   */
  public SplitCdataMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Splits a CDATA section into two adjacent CDATA sections",
           EnumSet.of (EMutationTargetType.ELEMENT, EMutationTargetType.CDATA),
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_AT,
                                                                     "Comma separated split positions (number of characters in the first section). Default is the middle")));
  }

  @Nullable
  private static CDATASection _getSingleCdataChild (@NonNull final Node aElement)
  {
    CDATASection ret = null;
    for (Node aChild = aElement.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild instanceof final CDATASection aCdata)
      {
        if (ret != null)
          return null;
        ret = aCdata;
      }
    return ret;
  }

  @Nullable
  private static CDATASection _getCdata (@NonNull final IMutationTarget aTarget)
  {
    return aTarget.getType () == EMutationTargetType.CDATA ? (CDATASection) aTarget.getNode ()
                                                          : _getSingleCdataChild (aTarget.getNode ());
  }

  private static void _split (@NonNull final CDATASection aCdata, final int nAt)
  {
    // Text.splitText would create a text node for the second part in some DOM implementations
    final String sData = aCdata.getData ();
    aCdata.setData (sData.substring (0, nAt));
    aCdata.getParentNode ()
          .insertBefore (aCdata.getOwnerDocument ().createCDATASection (sData.substring (nAt)), aCdata.getNextSibling ());
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    final CDATASection aCdata = _getCdata (aTarget);
    if (aCdata == null)
    {
      aCtx.error ("The " + aTarget.getDisplayName () + " must contain exactly one CDATA section");
      return ret;
    }
    final int nLength = aCdata.getLength ();
    if (nLength < 2)
    {
      aCtx.error ("A CDATA section with less than 2 characters cannot be split");
      return ret;
    }

    ICommonsList <Integer> aPositions = getIntegers (aCtx, PARAM_AT, 1);
    if (aPositions == null)
      return ret;
    if (aPositions.isEmpty ())
      aPositions = new CommonsArrayList <> (Integer.valueOf (nLength / 2));
    for (final Integer aPos : aPositions)
    {
      final int nAt = aPos.intValue ();
      if (nAt >= nLength)
      {
        aCtx.error ("The split position " + nAt + " must be less than the CDATA length " + nLength);
        return ret;
      }
      ret.add (IMutationVariant.of ("split CDATA at " + nAt, t -> _split (_getCdata (t), nAt)));
    }
    return ret;
  }
}
