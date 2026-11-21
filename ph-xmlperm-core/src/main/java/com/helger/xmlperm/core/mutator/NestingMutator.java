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
 * Mutator <code>nesting</code>: wraps the target element in the given number of nested elements, to
 * test the depth limits of parsers, validators and other processors.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class NestingMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "nesting";

  /** The default name of the wrapping elements */
  public static final String DEFAULT_NAME = "nest";

  /** The deepest nesting that is created */
  public static final int MAX_DEPTH = 2000;

  private static final String PARAM_DEPTHS = "depths";
  private static final String PARAM_NAME = "name";

  /**
   * Constructor
   */
  public NestingMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Wraps the target element in many nested elements",
           EnumSet.of (EMutationTargetType.ELEMENT),
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_DEPTHS,
                                                                     "Comma separated numbers of wrapping elements (default 10, 100, 1000; at most " +
                                                                                   MAX_DEPTH +
                                                                                   ")"),
                                    MutatorParam.optional (PARAM_NAME,
                                                           "The qualified name of the wrapping elements (default '" + DEFAULT_NAME + "')")));
  }

  private static void _nest (@NonNull final Node aNode, @NonNull final XmlName aName, final int nDepth)
  {
    final Node aParent = aNode.getParentNode ();
    final Node aRef = aNode.getNextSibling ();
    aParent.removeChild (aNode);
    Node aInner = aNode;
    for (int i = 0; i < nDepth; ++i)
    {
      final Element aWrapper = aNode.getOwnerDocument ().createElementNS (aName.namespaceUri (), aName.qname ());
      aWrapper.appendChild (aInner);
      aInner = aWrapper;
    }
    aParent.insertBefore (aInner, aRef);
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    ICommonsList <Integer> aDepths = getIntegers (aCtx, PARAM_DEPTHS, 1);
    if (aDepths == null)
      return ret;
    if (aDepths.isEmpty ())
      aDepths = new CommonsArrayList <> (Integer.valueOf (10), Integer.valueOf (100), Integer.valueOf (1000));
    final String sName = aCtx.getParameters ().has (PARAM_NAME) ? aCtx.getParameters ().getFirst (PARAM_NAME) : DEFAULT_NAME;
    final XmlName aName = XmlName.resolve (sName, aCtx.getNamespaceContext (), true, aCtx::error);
    if (aName == null)
      return ret;
    for (final Integer aDepth : aDepths)
    {
      final int nDepth = aDepth.intValue ();
      if (nDepth > MAX_DEPTH)
      {
        aCtx.error ("The depth " + nDepth + " is larger than the maximum of " + MAX_DEPTH);
        return ret;
      }
      ret.add (IMutationVariant.of ("depth " + nDepth, t -> _nest (t.getNode (), aName, nDepth)));
    }
    return ret;
  }
}
