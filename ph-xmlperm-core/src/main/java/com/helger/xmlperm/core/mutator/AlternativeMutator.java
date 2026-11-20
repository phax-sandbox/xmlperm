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
import org.w3c.dom.Comment;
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
 * Mutator <code>alternative</code>: each comment directly inside the target element contains an
 * XML fragment that replaces the whole target element. One variant per comment, in document order.
 * <p>
 * Example:
 *
 * <pre>
 * &lt;?xmute mutator="alternative"?&gt;
 * &lt;cbc:Note&gt;
 *   &lt;!--&lt;cbc:Note languageID="de"&gt;Hallo&lt;/cbc:Note&gt;--&gt;
 *   &lt;!--&lt;cbc:Remark&gt;Hello&lt;/cbc:Remark&gt;--&gt;
 *   Hello
 * &lt;/cbc:Note&gt;
 * </pre>
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class AlternativeMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "alternative";

  /**
   * Constructor
   */
  public AlternativeMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Replaces the target element with the XML fragments contained in its child comments",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> ());
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    final boolean bRoot = isRootElement (aTarget);
    int nIndex = 0;
    for (Node aChild = aTarget.getNode ().getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild instanceof final Comment aComment)
      {
        nIndex++;
        final String sFragment = aComment.getData ();
        final Node aFragment = aCtx.parseFragment (sFragment);
        if (aFragment == null)
          return ret;
        if (bRoot && !isValidRootFragment (aFragment))
        {
          aCtx.error ("The root element can only be replaced by exactly one element, but alternative " +
                      nIndex +
                      " is '" +
                      getDisplayValue (sFragment.trim ()) +
                      "'");
          return ret;
        }
        ret.add (IMutationVariant.of ("alternative " + nIndex + " '" + getDisplayValue (sFragment.trim ()) + "'",
                                      t -> ReplaceMutator.replaceWithFragment (t.getNode (), aFragment)));
      }
    if (ret.isEmpty ())
      aCtx.error ("The " + aTarget.getDisplayName () + " contains no comment with an alternative");
    return ret;
  }
}
