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
package com.helger.xmlperm.core;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;

import com.helger.annotation.Nonempty;

/**
 * A document type declaration written into a generated document, attached to the document (see
 * {@link #setOnDocument(Document)}) by the mutator <code>doctype</code> and written by
 * {@link XmlPermSerializer#getAsBytes(Document)} directly after the XML declaration. An entity
 * reference cannot be part of a DOM text node, so the mutator inserts {@link #PLACEHOLDER} as text
 * and the serialiser replaces it with the reference.
 *
 * @param declaration
 *        The complete document type declaration, e.g. <code>&lt;!DOCTYPE r&gt;</code>.
 * @param entityReference
 *        The raw entity reference replacing {@link #PLACEHOLDER}, e.g. <code>&amp;xmlperm;</code>,
 *        or <code>null</code> for none.
 * @author Philip Helger
 */
public record XmlPermDoctype (@NonNull @Nonempty String declaration, @Nullable String entityReference)
{
  /** The text that is replaced by the entity reference (private use characters) */
  public static final String PLACEHOLDER = "\uE000xmlperm-entity\uE000";

  private static final String USER_DATA_KEY = "xmlperm.doctype";

  /**
   * Attach this declaration to a document.
   *
   * @param aDoc
   *        The document. May not be <code>null</code>.
   */
  public void setOnDocument (@NonNull final Document aDoc)
  {
    aDoc.setUserData (USER_DATA_KEY, this, null);
  }

  /**
   * @param aDoc
   *        The document. May not be <code>null</code>.
   * @return The declaration attached to the document, <code>null</code> if none.
   */
  @Nullable
  public static XmlPermDoctype getOfDocument (@NonNull final Document aDoc)
  {
    return aDoc.getUserData (USER_DATA_KEY) instanceof final XmlPermDoctype aDoctype ? aDoctype : null;
  }
}
