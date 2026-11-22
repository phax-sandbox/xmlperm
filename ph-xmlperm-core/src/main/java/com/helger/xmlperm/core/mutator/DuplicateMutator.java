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
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.core.XmlPermDomHelper;

/**
 * Mutator <code>duplicate</code>: inserts copies of the target element or comment directly after
 * it. Each copy is preceded by a copy of the whitespace before the target, so that the indentation
 * is kept. One variant per count. The root element cannot be duplicated.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class DuplicateMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "duplicate";

  /** The key <code>count</code> */
  public static final String PARAM_COUNT = "count";

  /**
   * Constructor
   */
  public DuplicateMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Inserts copies of the target element or comment directly after it",
           EnumSet.of (EMutationTargetType.ELEMENT, EMutationTargetType.COMMENT),
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_COUNT,
                                                                     "Comma separated numbers of copies to add. Default is 1")));
  }

  private static void _duplicate (@NonNull final Node aNode, final int nCount)
  {
    final Node aParent = aNode.getParentNode ();
    final Text aWs = XmlPermDomHelper.getPrecedingWhitespace (aNode);
    final Node aRef = aNode.getNextSibling ();
    for (int i = 0; i < nCount; ++i)
    {
      if (aWs != null)
        aParent.insertBefore (aWs.cloneNode (false), aRef);
      aParent.insertBefore (aNode.cloneNode (true), aRef);
    }
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    if (isRootElement (aTarget))
    {
      aCtx.error ("The root element cannot be duplicated");
      return ret;
    }
    ICommonsList <Integer> aCounts = getIntegers (aCtx, PARAM_COUNT, 1);
    if (aCounts == null)
      return ret;
    if (aCounts.isEmpty ())
      aCounts = new CommonsArrayList <> (Integer.valueOf (1));
    for (final Integer aCount : aCounts)
    {
      final int nCount = aCount.intValue ();
      ret.add (IMutationVariant.of ("duplicate " + nCount + "x", t -> _duplicate (t.getNode (), nCount)));
    }
    return ret;
  }
}
