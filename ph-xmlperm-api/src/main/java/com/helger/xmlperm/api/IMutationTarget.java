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
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import com.helger.annotation.Nonempty;

/**
 * A resolved node in a DOM document that a mutation is applied to. Targets are resolved once in
 * the original document, to create the variants, and again in each copy of the document that a
 * variant is applied to.
 *
 * @author Philip Helger
 */
public interface IMutationTarget
{
  /**
   * @return The kind of the target. Never <code>null</code>.
   */
  @NonNull
  EMutationTargetType getType ();

  /**
   * @return The target node. It is an {@link Element}, {@link org.w3c.dom.Attr},
   *         {@link org.w3c.dom.Text}, {@link org.w3c.dom.CDATASection} or
   *         {@link org.w3c.dom.Comment} depending on {@link #getType()}. It is only
   *         <code>null</code> for an attribute that does not exist (yet).
   */
  @Nullable
  Node getNode ();

  /**
   * @return <code>true</code> if the target node exists. This is only <code>false</code> for an
   *         attribute target whose attribute is not present.
   */
  default boolean exists ()
  {
    return getNode () != null;
  }

  /**
   * @return For attribute targets the element that owns (or would own) the attribute. For all
   *         other targets <code>null</code>.
   */
  @Nullable
  Element getOwnerElement ();

  /**
   * @return For attribute targets the namespace URI of the attribute, or <code>null</code> for an
   *         attribute without namespace. Always <code>null</code> for other targets.
   */
  @Nullable
  String getAttributeNamespaceURI ();

  /**
   * @return For attribute targets the qualified name (optional prefix and local name) of the
   *         attribute. Always <code>null</code> for other targets.
   */
  @Nullable
  String getAttributeQName ();

  /**
   * @return A short, human readable description of the target, like <code>element cbc:Name</code>
   *         or <code>attribute currencyID</code>. Used in error messages. Never <code>null</code>.
   */
  @NonNull
  @Nonempty
  String getDisplayName ();
}
