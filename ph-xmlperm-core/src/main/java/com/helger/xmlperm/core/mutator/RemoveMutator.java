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
import org.w3c.dom.Attr;

import com.helger.annotation.style.IsSPIImplementation;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutationVariant;
import com.helger.xmlperm.core.XmlPermDomHelper;

/**
 * Mutator <code>remove</code>: removes the target node. An element, text node, CDATA section or
 * comment is removed together with the whitespace-only text node directly before it, so that no
 * empty line remains. The root element cannot be removed.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class RemoveMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "remove";

  /**
   * Constructor
   */
  public RemoveMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Removes the target element, attribute, text node, CDATA section or comment",
           EnumSet.allOf (EMutationTargetType.class),
           new CommonsArrayList <> ());
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    if (isRootElement (aTarget))
    {
      aCtx.error ("The root element cannot be removed");
      return ret;
    }
    if (aTarget.getType () == EMutationTargetType.ATTRIBUTE)
      ret.add (IMutationVariant.of ("remove", t -> t.getOwnerElement ().removeAttributeNode ((Attr) t.getNode ())));
    else
      ret.add (IMutationVariant.of ("remove", t -> XmlPermDomHelper.removeWithPrecedingWhitespace (t.getNode ())));
    return ret;
  }
}
