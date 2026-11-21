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
import org.jspecify.annotations.Nullable;
import org.w3c.dom.CDATASection;
import org.w3c.dom.Document;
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
 * Mutator <code>split-text</code>: splits a text node into two parts, separated by an empty comment
 * (<code>comment</code>) or a processing instruction (<code>pi</code>), or continued as a CDATA
 * section (<code>cdata</code>). The character content stays the same, so the XML Schema verdict does
 * not change; it tests consumers that read only the first text node.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class SplitTextMutator extends AbstractMutator
{
  /** Mutator name */
  public static final String NAME = "split-text";

  /** The target of the processing instruction that separates the parts */
  public static final String PI_TARGET = "split";

  private static final String PARAM_AT = "at";
  private static final String PARAM_WITH = "with";

  private static final String WITH_COMMENT = "comment";
  private static final String WITH_PI = "pi";
  private static final String WITH_CDATA = "cdata";
  private static final ICommonsList <String> ALL_WITH = new CommonsArrayList <> (WITH_COMMENT, WITH_PI, WITH_CDATA);

  /**
   * Constructor
   */
  public SplitTextMutator ()
  {
    super (NAME,
           new CommonsArrayList <> (),
           "Splits a text node by a comment, a processing instruction or a CDATA section, keeping the character content",
           EnumSet.of (EMutationTargetType.ELEMENT, EMutationTargetType.TEXT),
           new CommonsArrayList <> (MutatorParam.optionalRepeatable (PARAM_AT,
                                                                     "Comma separated split positions (number of characters in the first part). Default is the middle"),
                                    MutatorParam.optionalRepeatable (PARAM_WITH,
                                                                     "Comma separated separators: comment, pi, cdata (default: all)")));
  }

  @Nullable
  private static Text _getText (@NonNull final IMutationTarget aTarget)
  {
    if (aTarget.getType () == EMutationTargetType.TEXT)
      return (Text) aTarget.getNode ();
    for (Node aChild = aTarget.getNode ().getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (aChild instanceof final Text aText && !(aChild instanceof CDATASection) && !XmlPermDomHelper.isWhitespaceText (aChild))
        return aText;
    return null;
  }

  private static void _split (@NonNull final Text aText, final int nAt, @NonNull final String sWith)
  {
    final String sData = aText.getData ();
    final Document aDoc = aText.getOwnerDocument ();
    final Node aParent = aText.getParentNode ();
    final Node aRef = aText.getNextSibling ();
    aText.setData (sData.substring (0, nAt));
    final String sRest = sData.substring (nAt);
    switch (sWith)
    {
      case WITH_COMMENT -> {
        aParent.insertBefore (aDoc.createComment (""), aRef);
        aParent.insertBefore (aDoc.createTextNode (sRest), aRef);
      }
      case WITH_PI -> {
        aParent.insertBefore (aDoc.createProcessingInstruction (PI_TARGET, ""), aRef);
        aParent.insertBefore (aDoc.createTextNode (sRest), aRef);
      }
      default -> aParent.insertBefore (aDoc.createCDATASection (sRest), aRef);
    }
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IMutationVariant> createVariants (@NonNull final IMutationContext aCtx,
                                                         @NonNull final IMutationTarget aTarget)
  {
    final ICommonsList <IMutationVariant> ret = new CommonsArrayList <> ();
    final ICommonsList <String> aWith = getKeywords (aCtx, PARAM_WITH, ALL_WITH, ALL_WITH);
    ICommonsList <Integer> aPositions = getIntegers (aCtx, PARAM_AT, 1);
    if (aWith == null || aPositions == null)
      return ret;
    final Text aText = _getText (aTarget);
    if (aText == null)
    {
      aCtx.error ("The " + aTarget.getDisplayName () + " contains no text node that is not only whitespace");
      return ret;
    }
    final int nLength = aText.getLength ();
    if (nLength < 2)
    {
      aCtx.error ("A text with less than 2 characters cannot be split");
      return ret;
    }
    if (aPositions.isEmpty ())
      aPositions = new CommonsArrayList <> (Integer.valueOf (nLength / 2));
    for (final Integer aPos : aPositions)
    {
      final int nAt = aPos.intValue ();
      if (nAt >= nLength)
      {
        aCtx.error ("The split position " + nAt + " must be less than the text length " + nLength);
        return ret;
      }
      for (final String sWith : aWith)
        ret.add (IMutationVariant.of ("split at " + nAt + " by " + sWith, t -> _split (_getText (t), nAt, sWith)));
    }
    return ret;
  }
}
