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
import java.util.Objects;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.Text;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.string.StringParser;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedSet;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.api.SchemaElementInfo;
import com.helger.xmlperm.core.XmlPermDomHelper;

/**
 * Mutator <code>occurrence</code>: changes the number of sibling elements with the name of the
 * target element (same namespace and local name, same parent) - to the boundary values around
 * <code>min</code> (min - 1 and min) and <code>max</code> (max and max + 1), and to the counts in
 * <code>counts</code>. Elements are removed from the end; new ones are copies of the last element,
 * inserted after it with its indentation. Counts below <code>min</code> or above <code>max</code>
 * are known to be invalid. Without <code>min</code> and <code>max</code> the minOccurs and maxOccurs
 * of the element in the content model of its parent are taken from the schema, if known.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class OccurrenceMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "occurrence";

  /** The key <code>min</code> */
  public static final String PARAM_MIN = "min";
  /** The key <code>max</code> */
  public static final String PARAM_MAX = "max";
  private static final String PARAM_COUNTS = "counts";

  /** The value <code>unbounded</code> */
  public static final String UNBOUNDED = "unbounded";

  /** The largest count that is created, to keep the documents reasonable */
  private static final int MAX_COUNT = 1000;

  /**
   * Constructor
   */
  public OccurrenceMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Changes the number of sibling elements with the name of the target element",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> (MutatorParam.optional (PARAM_MIN,
                                                           "The minimum number (minOccurs): creates min - 1 (if >= 0) and min"),
                                    MutatorParam.optional (PARAM_MAX,
                                                           "The maximum number (maxOccurs) or 'unbounded': creates max and max + 1"),
                                    MutatorParam.optionalRepeatable (PARAM_COUNTS, "Comma separated exact numbers")));
  }

  @NonNull
  private static ICommonsList <Element> _getSameNamedSiblings (@NonNull final Element aElement)
  {
    final ICommonsList <Element> ret = new CommonsArrayList <> ();
    for (Node aChild = aElement.getParentNode ().getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild instanceof final Element aSibling &&
          Objects.equals (aSibling.getNamespaceURI (), aElement.getNamespaceURI ()) &&
          Objects.equals (aSibling.getLocalName (), aElement.getLocalName ()))
        ret.add (aSibling);
    return ret;
  }

  private static void _setCount (@NonNull final Element aElement, final int nCount)
  {
    final ICommonsList <Element> aSiblings = _getSameNamedSiblings (aElement);
    final Element aLast = aSiblings.getLastOrNull ();
    final Node aParent = aLast.getParentNode ();
    if (nCount < aSiblings.size ())
    {
      for (int i = aSiblings.size () - 1; i >= nCount; --i)
        XmlPermDomHelper.removeWithPrecedingWhitespace (aSiblings.get (i));
    }
    else
    {
      final Text aWs = XmlPermDomHelper.getPrecedingWhitespace (aLast);
      final Node aRef = aLast.getNextSibling ();
      for (int i = aSiblings.size (); i < nCount; ++i)
      {
        if (aWs != null)
          aParent.insertBefore (aWs.cloneNode (false), aRef);
        aParent.insertBefore (aLast.cloneNode (true), aRef);
      }
    }
  }

  /**
   * @return The maximum, -1 for unbounded, or <code>null</code> if not set (or an error was
   *         reported, then <code>aCtx</code> has an error).
   */
  @Nullable
  private static Integer _getMax (@NonNull final IMutationContext aCtx)
  {
    if (!aCtx.getParameters ().has (PARAM_MAX))
      return null;
    final String sMax = aCtx.getParameters ().getFirst (PARAM_MAX);
    if (sMax != null && UNBOUNDED.equals (sMax.trim ()))
      return Integer.valueOf (-1);
    final int nMax = sMax == null ? -1 : StringParser.parseInt (sMax.trim (), -1);
    if (nMax < 1)
    {
      aCtx.error ("Invalid value '" + sMax + "' of key '" + PARAM_MAX + "'. An integer >= 1 or '" + UNBOUNDED + "' is required");
      return null;
    }
    return Integer.valueOf (nMax);
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    if (isRootElement (aTarget))
    {
      aCtx.error ("The occurrence of the root element cannot be changed");
      return ret;
    }
    final ICommonsList <Integer> aExplicit = getIntegers (aCtx, PARAM_COUNTS, 0);
    Integer aMin = getInteger (aCtx, PARAM_MIN, 0, 0);
    Integer aMax = _getMax (aCtx);
    if (aExplicit == null || aMin == null || aCtx.getParameters ().has (PARAM_MAX) && aMax == null)
      return ret;
    boolean bHasMin = aCtx.getParameters ().has (PARAM_MIN);

    // Parameters win, the schema provides what they leave open
    final SchemaElementInfo aSchema = aCtx.getSchemaElementInfo (aTarget);
    if (aSchema != null)
    {
      if (!bHasMin && aSchema.minOccurs () != null)
      {
        aMin = aSchema.minOccurs ();
        bHasMin = true;
      }
      if (aMax == null && aSchema.maxOccurs () != null)
        aMax = aSchema.maxOccurs ();
    }
    final boolean bBoundedMax = aMax != null && aMax.intValue () >= 0;
    if (aExplicit.isEmpty () && !bHasMin && aMax == null)
    {
      aCtx.error ("At least one of the keys '" + PARAM_MIN + "', '" + PARAM_MAX + "' and '" + PARAM_COUNTS +
                  "', or a schema with the occurrence of the element, is required");
      return ret;
    }
    if (bHasMin && bBoundedMax && aMin.intValue () > aMax.intValue ())
    {
      aCtx.error ("The value of '" + PARAM_MIN + "' is larger than the value of '" + PARAM_MAX + "'");
      return ret;
    }

    final ICommonsOrderedSet <Integer> aCounts = new CommonsLinkedHashSet <> ();
    if (bHasMin)
    {
      if (aMin.intValue () > 0)
        aCounts.add (Integer.valueOf (aMin.intValue () - 1));
      aCounts.add (aMin);
    }
    if (bBoundedMax)
    {
      aCounts.add (aMax);
      aCounts.add (Integer.valueOf (aMax.intValue () + 1));
    }
    aCounts.addAll (aExplicit);

    final int nCurrent = _getSameNamedSiblings ((Element) aTarget.getNode ()).size ();
    for (final Integer aCount : aCounts)
    {
      final int nCount = aCount.intValue ();
      if (nCount == nCurrent)
        continue;
      if (nCount > MAX_COUNT)
      {
        aCtx.warn ("The count " + nCount + " is larger than " + MAX_COUNT + " and is skipped");
        continue;
      }
      final boolean bKnownInvalid = bHasMin && nCount < aMin.intValue () || bBoundedMax && nCount > aMax.intValue ();
      ret.add (IMutationVariant.of ("count " + nCount, bKnownInvalid, t -> _setCount ((Element) t.getNode (), nCount)));
    }
    return ret;
  }
}
