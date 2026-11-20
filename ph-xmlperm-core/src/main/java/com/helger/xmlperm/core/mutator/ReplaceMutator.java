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
 * Mutator <code>replace</code>: replaces the target node with an XML fragment. One variant per
 * fragment. The root element can only be replaced by a fragment with exactly one element and no
 * text.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class ReplaceMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "replace";

  private static final String PARAM_XML = "xml";

  /**
   * Constructor
   */
  public ReplaceMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Replaces the target node with an XML fragment",
           EnumSet.of (EMutationTargetType.ELEMENT,
                       EMutationTargetType.TEXT,
                       EMutationTargetType.CDATA,
                       EMutationTargetType.COMMENT),
           new CommonsArrayList <> (MutatorParam.requiredRepeatable (PARAM_XML,
                                                                     "The replacement XML fragment. The key may be repeated")));
  }

  /**
   * Replace a node with the content of a parsed fragment.
   *
   * @param aNode
   *        The node to replace. May not be <code>null</code>.
   * @param aFragment
   *        The parsed fragment. May not be <code>null</code>.
   */
  static void replaceWithFragment (@NonNull final Node aNode, @NonNull final Node aFragment)
  {
    final Node aParent = aNode.getParentNode ();
    final Node aNext = aNode.getNextSibling ();
    // Remove first - a document may not have two root elements at the same time
    aParent.removeChild (aNode);
    insertFragment (aFragment, aParent, aNext);
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    final boolean bRoot = isRootElement (aTarget);
    for (final String sFragment : aCtx.getParameters ().getAll (PARAM_XML))
    {
      final Node aFragment = aCtx.parseFragment (sFragment);
      if (aFragment == null)
        return ret;
      if (bRoot && !isValidRootFragment (aFragment))
      {
        aCtx.error ("The root element can only be replaced by exactly one element, but got '" + sFragment + "'");
        return ret;
      }
      ret.add (IMutationVariant.of ("replace with '" + getDisplayValue (sFragment) + "'",
                                    t -> replaceWithFragment (t.getNode (), aFragment)));
    }
    return ret;
  }
}
