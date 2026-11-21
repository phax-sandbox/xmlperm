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

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Document;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.charset.EUnicodeBOM;
import com.helger.base.io.nonblocking.NonBlockingByteArrayOutputStream;

/**
 * Serialises generated documents.
 * <p>
 * The output is UTF-8 encoded, starts with the XML declaration
 * <code>&lt;?xml version="1.0" encoding="UTF-8"?&gt;</code> and puts each top-level node
 * (comments and processing instructions outside the root element, and the root element itself) on
 * its own line. Inside the root element, all whitespace is written exactly as it is in the DOM, so
 * the original indentation is kept. Things the DOM does not preserve are normalised: attribute
 * quotes become double quotes, empty elements are written as <code>&lt;x/&gt;</code>, entity and
 * character references are written as the character they stand for (where needed escaped), and
 * attributes may be reordered. Missing namespace declarations of mutated nodes are added. See
 * {@link XmlPermDomWriter} for the details.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class XmlPermSerializer
{
  private static final String UTF8_DECLARATION = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>";

  private XmlPermSerializer ()
  {}

  /**
   * Write a document to an output stream. The stream is not closed.
   *
   * @param aDoc
   *        The document to write. May not be <code>null</code>.
   * @param aOS
   *        The stream to write to. May not be <code>null</code>.
   * @throws IOException
   *         in case of a write error
   */
  public static void write (@NonNull final Document aDoc, @NonNull final OutputStream aOS) throws IOException
  {
    new XmlPermDomWriter (aOS).write (aDoc);
  }

  private static byte @NonNull [] _getAsUtf8Bytes (@NonNull final Document aDoc)
  {
    try (final NonBlockingByteArrayOutputStream aBAOS = new NonBlockingByteArrayOutputStream ())
    {
      write (aDoc, aBAOS);
      return aBAOS.toByteArray ();
    }
    catch (final IOException ex)
    {
      throw new IllegalStateException ("Failed to serialise the XML document", ex);
    }
  }

  @NonNull
  private static String _addDoctype (@NonNull final String sText, @NonNull final XmlPermDoctype aDoctype)
  {
    // After the XML declaration and its line break
    final int nInsert = sText.startsWith (UTF8_DECLARATION) ? UTF8_DECLARATION.length () + 1 : 0;
    String ret = sText.substring (0, nInsert) + aDoctype.declaration () + "\n" + sText.substring (nInsert);
    if (aDoctype.entityReference () != null)
      ret = ret.replace (XmlPermDoctype.PLACEHOLDER, aDoctype.entityReference ());
    return ret;
  }

  private static byte @NonNull [] _encode (@NonNull final String sUtf8Text, @NonNull final XmlPermEncoding aEncoding)
  {
    // The declared encoding, then every character the charset cannot encode as character reference -
    // the encoding mutator ensures they only occur in text and attribute values
    String s = sUtf8Text;
    if (s.startsWith (UTF8_DECLARATION))
      s = UTF8_DECLARATION.replace ("UTF-8", aEncoding.declaredEncoding ()) + s.substring (UTF8_DECLARATION.length ());
    return _toBytes (s, aEncoding);
  }

  private static byte @NonNull [] _toBytes (@NonNull final String s, @NonNull final XmlPermEncoding aEncoding)
  {
    final CharsetEncoder aEncoder = aEncoding.charset ().newEncoder ();
    final StringBuilder aSB = new StringBuilder (s.length ());
    s.codePoints ().forEach (c -> {
      final String sChar = Character.toString (c);
      if (aEncoder.canEncode (sChar))
        aSB.append (sChar);
      else
        aSB.append ("&#").append (c).append (';');
    });
    final byte [] aBytes = aSB.toString ().getBytes (aEncoding.charset ());
    if (aEncoding.bom () == null)
      return aBytes;
    final byte [] aBOM = aEncoding.bom ().getAllBytes ();
    final byte [] ret = new byte [aBOM.length + aBytes.length];
    System.arraycopy (aBOM, 0, ret, 0, aBOM.length);
    System.arraycopy (aBytes, 0, ret, aBOM.length, aBytes.length);
    return ret;
  }

  /**
   * Serialise a document to a byte array. A document with an {@link XmlPermEncoding} attached is
   * encoded accordingly, all others as UTF-8; an attached {@link XmlPermDoctype} is written after the
   * XML declaration.
   *
   * @param aDoc
   *        The document to write. May not be <code>null</code>.
   * @return The encoded document. Never <code>null</code>.
   */
  public static byte @NonNull [] getAsBytes (@NonNull final Document aDoc)
  {
    final byte [] aUtf8 = _getAsUtf8Bytes (aDoc);
    final XmlPermDoctype aDoctype = XmlPermDoctype.getOfDocument (aDoc);
    final XmlPermEncoding aEncoding = XmlPermEncoding.getOfDocument (aDoc);
    final XmlPermXmlDeclaration aXmlDecl = XmlPermXmlDeclaration.getOfDocument (aDoc);
    if (aDoctype == null && aEncoding == null && aXmlDecl == null)
      return aUtf8;
    String sText = new String (aUtf8, StandardCharsets.UTF_8);
    if (aDoctype != null)
      sText = _addDoctype (sText, aDoctype);
    if (aXmlDecl != null && sText.startsWith (UTF8_DECLARATION))
    {
      // Written last, with the declared encoding
      final String sEncoding = aEncoding == null ? "UTF-8" : aEncoding.declaredEncoding ();
      sText = aXmlDecl.getAsString (sEncoding) + sText.substring (UTF8_DECLARATION.length () + 1);
      return aEncoding == null ? sText.getBytes (StandardCharsets.UTF_8) : _toBytes (sText, aEncoding);
    }
    return aEncoding == null ? sText.getBytes (StandardCharsets.UTF_8) : _encode (sText, aEncoding);
  }

  /**
   * Decode bytes created by {@link #getAsBytes(Document)}, without a byte order mark.
   *
   * @param aBytes
   *        The bytes. May not be <code>null</code>.
   * @param aDoc
   *        The document they were created from. May not be <code>null</code>.
   * @return The text. Never <code>null</code>.
   */
  @NonNull
  public static String getAsString (final byte @NonNull [] aBytes, @NonNull final Document aDoc)
  {
    final XmlPermEncoding aEncoding = XmlPermEncoding.getOfDocument (aDoc);
    final EUnicodeBOM eBOM = EUnicodeBOM.getFromBytesOrNull (aBytes);
    final int nOffset = eBOM == null ? 0 : eBOM.getByteCount ();
    return new String (aBytes,
                       nOffset,
                       aBytes.length - nOffset,
                       aEncoding == null ? StandardCharsets.UTF_8 : aEncoding.charset ());
  }

  /**
   * Serialise a document to a string.
   *
   * @param aDoc
   *        The document to write. May not be <code>null</code>.
   * @return The serialised document, including the XML declaration. Never <code>null</code>.
   */
  @NonNull
  public static String getAsString (@NonNull final Document aDoc)
  {
    // The content as UTF-8, regardless of an attached encoding
    return new String (_getAsUtf8Bytes (aDoc), StandardCharsets.UTF_8);
  }
}
