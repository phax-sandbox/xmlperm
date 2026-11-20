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
package com.helger.xmlperm.api;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.CDATASection;
import org.w3c.dom.Comment;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.Text;

import com.helger.annotation.Nonempty;
import com.helger.base.id.IHasID;
import com.helger.base.lang.EnumHelper;

/**
 * The kinds of XML nodes a mutation can be applied to.
 *
 * @author Philip Helger
 */
public enum EMutationTargetType implements IHasID <String>
{
  /** An element, including its attributes and its content */
  ELEMENT ("element"),
  /** An attribute of an element. The attribute does not need to exist (e.g. to add it). */
  ATTRIBUTE ("attribute"),
  /** A text node */
  TEXT ("text"),
  /** A CDATA section */
  CDATA ("cdata"),
  /** A comment */
  COMMENT ("comment");

  private final String m_sID;

  EMutationTargetType (@NonNull @Nonempty final String sID)
  {
    m_sID = sID;
  }

  /**
   * @return The ID as used in the <code>node</code> key of a mutation declaration. Never
   *         <code>null</code>.
   */
  @NonNull
  @Nonempty
  public String getID ()
  {
    return m_sID;
  }

  /**
   * Determine the target type of the passed DOM node.
   *
   * @param aNode
   *        The node to check. May be <code>null</code>.
   * @return <code>null</code> if the node is <code>null</code> or of an unsupported kind (e.g. a
   *         processing instruction or the document itself).
   */
  @Nullable
  public static EMutationTargetType getFromNodeOrNull (@Nullable final Node aNode)
  {
    // CDATASection extends Text, so it must be checked first
    if (aNode instanceof CDATASection)
      return CDATA;
    if (aNode instanceof Text)
      return TEXT;
    if (aNode instanceof Element)
      return ELEMENT;
    if (aNode instanceof Attr)
      return ATTRIBUTE;
    if (aNode instanceof Comment)
      return COMMENT;
    return null;
  }

  /**
   * Find the target type with the passed ID.
   *
   * @param sID
   *        The ID to search, case sensitive. May be <code>null</code>.
   * @return <code>null</code> if no such target type exists.
   */
  @Nullable
  public static EMutationTargetType getFromIDOrNull (@Nullable final String sID)
  {
    return EnumHelper.getFromIDOrNull (EMutationTargetType.class, sID);
  }
}
