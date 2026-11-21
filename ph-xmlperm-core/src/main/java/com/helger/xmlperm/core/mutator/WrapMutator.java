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
import com.helger.xmlperm.core.XmlName;

/**
 * Mutator <code>wrap</code>: wraps the target element in a new element. One variant per name. An
 * unprefixed name is in the default namespace in scope at the declaration.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class WrapMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "wrap";

  private static final String PARAM_NAME = "name";

  /**
   * Constructor
   */
  public WrapMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Wraps the target element in a new element",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> (MutatorParam.requiredRepeatable (PARAM_NAME,
                                                                     "Comma separated qualified names of the wrapping element")));
  }

  private static void _wrap (@NonNull final Node aNode, @NonNull final XmlName aName)
  {
    final Element aWrapper = aNode.getOwnerDocument ().createElementNS (aName.namespaceUri (), aName.qname ());
    aNode.getParentNode ().replaceChild (aWrapper, aNode);
    aWrapper.appendChild (aNode);
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    for (final String sName : aCtx.getParameters ().getAllSplit (PARAM_NAME, ",", true))
    {
      final XmlName aName = XmlName.resolve (sName, aCtx.getNamespaceContext (), true, aCtx::error);
      if (aName == null)
        return ret;
      ret.add (IMutationVariant.of ("wrap in " + aName.qname (), t -> _wrap (t.getNode (), aName)));
    }
    if (ret.isEmpty ())
      aCtx.error ("The key '" + PARAM_NAME + "' contains no name");
    return ret;
  }
}
