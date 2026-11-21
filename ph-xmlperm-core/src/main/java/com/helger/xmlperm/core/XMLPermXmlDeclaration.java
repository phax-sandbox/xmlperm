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
 * How the XML declaration of a generated document is written, attached to the document (see
 * {@link #setOnDocument(Document)}) by the mutator <code>xml-declaration</code>.
 *
 * @param omitted
 *        <code>true</code> to write no XML declaration at all.
 * @param version
 *        The version, e.g. <code>1.0</code>.
 * @param withEncoding
 *        <code>true</code> to write the encoding (the one of an attached {@link XMLPermEncoding},
 *        else UTF-8).
 * @param standalone
 *        The standalone value, <code>null</code> for none.
 * @param quote
 *        The quote character, <code>"</code> or <code>'</code>.
 * @author Philip Helger
 */
public record XMLPermXmlDeclaration (boolean omitted,
                                     @NonNull @Nonempty String version,
                                     boolean withEncoding,
                                     @Nullable String standalone,
                                     char quote)
{
  private static final String USER_DATA_KEY = "xmlperm.xmldeclaration";

  /**
   * @param sEncoding
   *        The encoding name. May not be <code>null</code>.
   * @return The declaration including the line break, or the empty string if omitted.
   */
  @NonNull
  public String getAsString (@NonNull final String sEncoding)
  {
    if (omitted)
      return "";
    final StringBuilder aSB = new StringBuilder ("<?xml version=").append (quote).append (version).append (quote);
    if (withEncoding)
      aSB.append (" encoding=").append (quote).append (sEncoding).append (quote);
    if (standalone != null)
      aSB.append (" standalone=").append (quote).append (standalone).append (quote);
    return aSB.append ("?>\n").toString ();
  }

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
   * @return The declaration attached to the document, <code>null</code> for the default.
   */
  @Nullable
  public static XMLPermXmlDeclaration getOfDocument (@NonNull final Document aDoc)
  {
    return aDoc.getUserData (USER_DATA_KEY) instanceof final XMLPermXmlDeclaration aDecl ? aDecl : null;
  }
}
