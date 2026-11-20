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

/**
 * Mutator <code>unwrap</code>: replaces the target element with its child nodes, so the element
 * tags and attributes disappear while the content stays. The root element cannot be unwrapped.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class UnwrapMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "unwrap";

  /**
   * Constructor
   */
  public UnwrapMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Replaces the target element with its child nodes",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> ());
  }

  private static void _unwrap (@NonNull final Node aNode)
  {
    final Node aParent = aNode.getParentNode ();
    while (aNode.getFirstChild () != null)
      aParent.insertBefore (aNode.getFirstChild (), aNode);
    aParent.removeChild (aNode);
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    if (isRootElement (aTarget))
    {
      aCtx.error ("The root element cannot be unwrapped");
      return ret;
    }
    ret.add (IMutationVariant.of ("unwrap", t -> _unwrap (t.getNode ())));
    return ret;
  }
}
