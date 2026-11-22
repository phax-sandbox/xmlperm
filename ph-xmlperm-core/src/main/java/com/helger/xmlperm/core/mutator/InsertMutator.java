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
 * Mutator <code>insert</code> (alias <code>add</code>): inserts new content.
 * <ul>
 * <li>For an element, text node, CDATA section or comment target, the XML fragments from
 * <code>xml</code> are inserted <code>before</code> or <code>after</code> the target (default
 * <code>after</code>), or as <code>first-child</code> or <code>last-child</code> of an element. For
 * an element or comment target, the whitespace before the target is copied, so that the
 * indentation is kept for <code>before</code> and <code>after</code>. One variant per fragment and
 * position.</li>
 * <li>For an attribute target, the attribute must not exist yet. It is added with each value from
 * <code>value</code> (default: the empty string). One variant per value.</li>
 * </ul>
 * Fragments may use all namespace prefixes in scope at the declaration. Nothing can be inserted
 * before or after the root element.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class InsertMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "insert";

  /** The key <code>xml</code> */
  public static final String PARAM_XML = "xml";
  /** The key <code>position</code> */
  public static final String PARAM_POSITION = "position";
  /** The key <code>value</code> */
  public static final String PARAM_VALUE = "value";

  /** The position <code>before</code> */
  public static final String POS_BEFORE = "before";
  /** The position <code>after</code> */
  public static final String POS_AFTER = "after";
  /** The position <code>first-child</code> */
  public static final String POS_FIRST_CHILD = "first-child";
  /** The position <code>last-child</code> */
  public static final String POS_LAST_CHILD = "last-child";

  /**
   * Constructor
   */
  public InsertMutator ()
  {
    super (NAME,
           new CommonsArrayList <> ("add"),
           "Inserts XML fragments relative to the target, or adds a missing attribute",
           EnumSet.allOf (EMutationTargetType.class),
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_XML,
                                                                     "The XML fragment to insert. The key may be repeated"),
                                    MutatorParam.optionalRepeatable (PARAM_POSITION,
                                                                     "Comma separated positions: before, after (default), first-child, last-child"),
                                    MutatorParam.optionalRepeatable (PARAM_VALUE,
                                                                     "Attributes only: the value of the new attribute. The key may be repeated")));
  }

  @Override
  public boolean isSupportingAbsentAttribute ()
  {
    return true;
  }

  private static void _insert (@NonNull final IMutationTarget aTarget,
                               @NonNull final Node aFragment,
                               @NonNull final String sPos)
  {
    final Node aNode = aTarget.getNode ();
    final Node aParent = aNode.getParentNode ();
    final boolean bCopyWs = aTarget.getType () == EMutationTargetType.ELEMENT ||
                            aTarget.getType () == EMutationTargetType.COMMENT;
    final Text aWs = bCopyWs ? XmlPermDomHelper.getPrecedingWhitespace (aNode) : null;
    switch (sPos)
    {
      case POS_BEFORE:
        insertFragment (aFragment, aParent, aNode);
        if (aWs != null)
          aParent.insertBefore (aWs.cloneNode (false), aNode);
        break;
      case POS_AFTER:
      {
        final Node aRef = aNode.getNextSibling ();
        if (aWs != null)
          aParent.insertBefore (aWs.cloneNode (false), aRef);
        insertFragment (aFragment, aParent, aRef);
        break;
      }
      case POS_FIRST_CHILD:
        insertFragment (aFragment, aNode, aNode.getFirstChild ());
        break;
      default:
        insertFragment (aFragment, aNode, null);
        break;
    }
  }

  @NonNull
  private static ICommonsList <IMutationVariant> _createAttributeVariants (@NonNull final IMutationContext aCtx,
                                                                          @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    if (aTarget.exists ())
    {
      aCtx.error ("The " + aTarget.getDisplayName () + " already exists");
      return ret;
    }
    if (aCtx.getParameters ().has (PARAM_XML) || aCtx.getParameters ().has (PARAM_POSITION))
    {
      aCtx.error ("The keys '" + PARAM_XML + "' and '" + PARAM_POSITION + "' cannot be used for attributes");
      return ret;
    }
    final ICommonsList <String> aValues = aCtx.getParameters ().getAll (PARAM_VALUE);
    if (aValues.isEmpty ())
      aValues.add ("");
    final String sNamespaceUri = aTarget.getAttributeNamespaceUri ();
    final String sQName = aTarget.getAttributeQName ();
    for (final String sValue : aValues)
      ret.add (IMutationVariant.of ("add attribute " + sQName + "='" + getDisplayValue (sValue) + "'",
                                    t -> t.getOwnerElement ().setAttributeNS (sNamespaceUri, sQName, sValue)));
    return ret;
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    if (aTarget.getType () == EMutationTargetType.ATTRIBUTE)
      return _createAttributeVariants (aCtx, aTarget);

    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    if (aCtx.getParameters ().has (PARAM_VALUE))
    {
      aCtx.error ("The key '" + PARAM_VALUE + "' can only be used for attributes");
      return ret;
    }
    final ICommonsList <String> aFragments = aCtx.getParameters ().getAll (PARAM_XML);
    if (aFragments.isEmpty ())
    {
      aCtx.error ("The key '" + PARAM_XML + "' is required");
      return ret;
    }
    final ICommonsList <String> aPositions = getKeywords (aCtx,
                                                          PARAM_POSITION,
                                                          new CommonsArrayList <> (POS_BEFORE,
                                                                                   POS_AFTER,
                                                                                   POS_FIRST_CHILD,
                                                                                   POS_LAST_CHILD),
                                                          new CommonsArrayList <> (POS_AFTER));
    if (aPositions == null)
      return ret;
    for (final String sPos : aPositions)
    {
      final boolean bChild = POS_FIRST_CHILD.equals (sPos) || POS_LAST_CHILD.equals (sPos);
      if (bChild && aTarget.getType () != EMutationTargetType.ELEMENT)
      {
        aCtx.error ("The position '" + sPos + "' requires an element target");
        return ret;
      }
      if (!bChild && isRootElement (aTarget))
      {
        aCtx.error ("Nothing can be inserted '" + sPos + "' the root element");
        return ret;
      }
    }

    for (final String sFragment : aFragments)
    {
      final Node aFragment = aCtx.parseFragment (sFragment);
      if (aFragment == null)
        return ret;
      for (final String sPos : aPositions)
        ret.add (IMutationVariant.of ("insert " + sPos + " '" + getDisplayValue (sFragment) + "'",
                                      t -> _insert (t, aFragment, sPos)));
    }
    return ret;
  }
}
