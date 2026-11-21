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
import java.util.Random;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsSet;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.core.XmlPermDomHelper;

/**
 * Mutator <code>reorder</code>: changes the order of the child elements of the target element.
 * Each child element is moved together with its unit (the whitespace, comments and processing
 * instructions directly before it); whitespace after the last child element stays at the end. The
 * original order is never created as a variant.
 * <p>
 * Modes:
 * <ul>
 * <li><code>all</code> (default): all permutations in lexicographic order, at most
 * <code>max</code> (default 100). A warning is reported if there are more.</li>
 * <li><code>reverse</code>: the reversed order only.</li>
 * <li><code>random</code>: <code>count</code> (default 10) distinct random permutations,
 * reproducible via the seed.</li>
 * </ul>
 * The target element must have at least two child elements and no text content other than
 * whitespace.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class ReorderMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "reorder";
  /** Default maximum number of permutations in mode <code>all</code> */
  public static final int DEFAULT_MAX = 100;
  /** Default number of permutations in mode <code>random</code> */
  public static final int DEFAULT_COUNT = 10;

  private static final String PARAM_MODE = "mode";
  private static final String PARAM_MAX = "max";
  private static final String PARAM_COUNT = "count";

  private static final String MODE_ALL = "all";
  private static final String MODE_REVERSE = "reverse";
  private static final String MODE_RANDOM = "random";

  /**
   * Constructor
   */
  public ReorderMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Changes the order of the child elements of the target element",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> (MutatorParam.optional (PARAM_MODE, "all (default), reverse or random"),
                                    MutatorParam.optional (PARAM_MAX,
                                                           "Mode all: the maximum number of permutations. Default is " +
                                                                      DEFAULT_MAX),
                                    MutatorParam.optional (PARAM_COUNT,
                                                           "Mode random: the number of permutations. Default is " +
                                                                        DEFAULT_COUNT)));
  }

  /**
   * Rearrange the array into the lexicographically next permutation.
   *
   * @return <code>false</code> if the array was the last permutation
   */
  private static boolean _nextPermutation (final int @NonNull [] a)
  {
    int i = a.length - 2;
    while (i >= 0 && a[i] >= a[i + 1])
      i--;
    if (i < 0)
      return false;
    int j = a.length - 1;
    while (a[j] <= a[i])
      j--;
    int nTmp = a[i];
    a[i] = a[j];
    a[j] = nTmp;
    for (int l = i + 1, r = a.length - 1; l < r; l++, r--)
    {
      nTmp = a[l];
      a[l] = a[r];
      a[r] = nTmp;
    }
    return true;
  }

  /**
   * @return n! - 1 (the number of non-identity permutations), capped at {@link Long#MAX_VALUE}
   */
  private static long _getPermutationCount (final int n)
  {
    long ret = 1;
    for (int i = 2; i <= n; ++i)
    {
      if (ret > Long.MAX_VALUE / i)
        return Long.MAX_VALUE;
      ret *= i;
    }
    return ret - 1;
  }

  private static boolean _isIdentity (final int @NonNull [] a)
  {
    for (int i = 0; i < a.length; ++i)
      if (a[i] != i)
        return false;
    return true;
  }

  @NonNull
  private static String _getName (final int @NonNull [] a)
  {
    final StringBuilder aSB = new StringBuilder ("reorder ");
    for (int i = 0; i < a.length; ++i)
    {
      if (i > 0)
        aSB.append (',');
      // 1-based original positions
      aSB.append (a[i] + 1);
    }
    return aSB.toString ();
  }

  private static void _reorder (@NonNull final Element aElement, final int @NonNull [] aPermutation)
  {
    final ICommonsList <Element> aChildren = XmlPermDomHelper.getChildElements (aElement);
    final ICommonsList <ICommonsList <Node>> aUnits = new CommonsArrayList <> (aChildren.size ());
    for (final Element aChild : aChildren)
      aUnits.add (XmlPermDomHelper.getUnit (aChild));
    final Node aRef = aChildren.getLastOrNull ().getNextSibling ();
    for (final ICommonsList <Node> aUnit : aUnits)
      for (final Node aNode : aUnit)
        aElement.removeChild (aNode);
    for (final int nIndex : aPermutation)
      for (final Node aNode : aUnits.get (nIndex))
        aElement.insertBefore (aNode, aRef);
  }

  @NonNull
  private static IMutationVariant _createVariant (final int @NonNull [] aPermutation)
  {
    final int [] aCopy = aPermutation.clone ();
    return IMutationVariant.of (_getName (aCopy), t -> _reorder ((Element) t.getNode (), aCopy));
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    final ICommonsList <String> aModes = getKeywords (aCtx,
                                                      PARAM_MODE,
                                                      new CommonsArrayList <> (MODE_ALL, MODE_REVERSE, MODE_RANDOM),
                                                      new CommonsArrayList <> (MODE_ALL));
    final Integer aMax = getInteger (aCtx, PARAM_MAX, DEFAULT_MAX, 1);
    final Integer aCount = getInteger (aCtx, PARAM_COUNT, DEFAULT_COUNT, 1);
    if (aModes == null || aMax == null || aCount == null)
      return ret;
    if (aModes.size () != 1)
    {
      aCtx.error ("The key '" + PARAM_MODE + "' requires exactly one value");
      return ret;
    }

    final Element aElement = (Element) aTarget.getNode ();
    for (Node aChild = aElement.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild.getNodeType () == Node.CDATA_SECTION_NODE ||
          (aChild.getNodeType () == Node.TEXT_NODE && !XmlPermDomHelper.isWhitespaceText (aChild)))
      {
        aCtx.error ("The " + aTarget.getDisplayName () + " has mixed content and cannot be reordered");
        return ret;
      }
    final int n = XmlPermDomHelper.getChildElements (aElement).size ();
    if (n < 2)
    {
      aCtx.error ("The " + aTarget.getDisplayName () + " has less than 2 child elements and cannot be reordered");
      return ret;
    }

    final int [] aPerm = new int [n];
    for (int i = 0; i < n; ++i)
      aPerm[i] = i;
    final long nTotal = _getPermutationCount (n);

    switch (aModes.getFirstOrNull ())
    {
      case MODE_REVERSE:
      {
        for (int i = 0; i < n; ++i)
          aPerm[i] = n - 1 - i;
        ret.add (_createVariant (aPerm));
        break;
      }
      case MODE_RANDOM:
      {
        final int nWanted = (int) Math.min (aCount.intValue (), nTotal);
        final Random aRandom = aCtx.getRandom ();
        final ICommonsSet <String> aSeen = new CommonsHashSet <> ();
        while (ret.size () < nWanted)
        {
          // Fisher-Yates shuffle
          for (int i = n - 1; i > 0; --i)
          {
            final int j = aRandom.nextInt (i + 1);
            final int nTmp = aPerm[i];
            aPerm[i] = aPerm[j];
            aPerm[j] = nTmp;
          }
          if (!_isIdentity (aPerm) && aSeen.add (Arrays.toString (aPerm)))
            ret.add (_createVariant (aPerm));
        }
        break;
      }
      default:
      {
        // All permutations in lexicographic order, skipping the identity
        final int nMax = aMax.intValue ();
        while (ret.size () < nMax && _nextPermutation (aPerm))
          ret.add (_createVariant (aPerm));
        if (nTotal > nMax)
          aCtx.warn ("Only the first " + nMax + " of " + nTotal + " permutations of " + aTarget.getDisplayName () +
                     " are created");
        break;
      }
    }
    return ret;
  }
}
