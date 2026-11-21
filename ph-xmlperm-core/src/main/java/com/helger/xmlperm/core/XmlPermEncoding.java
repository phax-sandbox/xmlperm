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

import java.nio.charset.Charset;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;

import com.helger.annotation.Nonempty;
import com.helger.base.charset.EUnicodeBOM;

/**
 * How a generated document is encoded, if not as UTF-8: the charset of the bytes, the name in the
 * XML declaration and whether a byte order mark is written. It is attached to a document (see
 * {@link #setOnDocument(Document)}) by mutators like <code>encoding</code> and used by
 * {@link XmlPermSerializer#getAsBytes(Document)}.
 *
 * @param charset
 *        The charset of the bytes. Characters it cannot encode are written as character references.
 * @param declaredEncoding
 *        The encoding name written in the XML declaration (may differ from the charset on purpose).
 * @param bom
 *        The byte order mark to write before the document, <code>null</code> for none.
 * @author Philip Helger
 */
public record XmlPermEncoding (@NonNull Charset charset, @NonNull @Nonempty String declaredEncoding, @Nullable EUnicodeBOM bom)
{
  /** The key of the user data of a document */
  private static final String USER_DATA_KEY = "xmlperm.encoding";

  /**
   * Attach this encoding to a document.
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
   * @return The encoding attached to the document, <code>null</code> for UTF-8 (the default).
   */
  @Nullable
  public static XmlPermEncoding getOfDocument (@NonNull final Document aDoc)
  {
    return aDoc.getUserData (USER_DATA_KEY) instanceof final XmlPermEncoding aEncoding ? aEncoding : null;
  }
}
