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
import java.nio.charset.StandardCharsets;

import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerConfigurationException;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Document;
import org.w3c.dom.Node;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.io.nonblocking.NonBlockingByteArrayOutputStream;

/**
 * Serialises generated documents with the JDK built-in identity transformer.
 * <p>
 * The output is UTF-8 encoded, starts with the XML declaration
 * <code>&lt;?xml version="1.0" encoding="UTF-8"?&gt;</code> and puts each top-level node
 * (comments and processing instructions outside the root element, and the root element itself) on
 * its own line. Inside the root element, all whitespace is written exactly as it is in the DOM, so
 * the original indentation is kept. Things the DOM does not preserve are normalised: attribute
 * quotes become double quotes, empty elements are written as <code>&lt;x/&gt;</code>, entity and
 * character references are written as the character they stand for (where needed escaped), and
 * attributes may be reordered.
 * <p>
 * Each thread uses its own transformer, which is created on first use, so serialising is cheap and
 * thread-safe.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class XMLPermSerializer
{
  private static final byte [] XML_DECLARATION = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n".getBytes (StandardCharsets.US_ASCII);
  private static final byte [] NEWLINE = { '\n' };

  // TransformerFactory instances are not guaranteed to be thread-safe, so each thread gets its own
  // transformer from a synchronized factory
  private static final TransformerFactory TRANSFORMER_FACTORY = TransformerFactory.newDefaultInstance ();
  private static final ThreadLocal <Transformer> TRANSFORMER = ThreadLocal.withInitial (XMLPermSerializer::_createTransformer);

  private XMLPermSerializer ()
  {}

  @NonNull
  private static Transformer _createTransformer ()
  {
    try
    {
      final Transformer ret;
      synchronized (TRANSFORMER_FACTORY)
      {
        ret = TRANSFORMER_FACTORY.newTransformer ();
      }
      ret.setOutputProperty (OutputKeys.OMIT_XML_DECLARATION, "yes");
      ret.setOutputProperty (OutputKeys.ENCODING, StandardCharsets.UTF_8.name ());
      ret.setOutputProperty (OutputKeys.INDENT, "no");
      return ret;
    }
    catch (final TransformerConfigurationException ex)
    {
      throw new IllegalStateException ("Failed to create the JDK identity transformer", ex);
    }
  }

  /**
   * Write a document to an output stream. The stream is not closed.
   *
   * @param aDoc
   *        The document to write. May not be <code>null</code>.
   * @param aOS
   *        The stream to write to. May not be <code>null</code>.
   * @throws IOException
   *         in case of a write or serialisation error
   */
  public static void write (@NonNull final Document aDoc, @NonNull final OutputStream aOS) throws IOException
  {
    final Transformer aTransformer = TRANSFORMER.get ();
    aOS.write (XML_DECLARATION);
    for (Node aChild = aDoc.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
    {
      // The DOM does not keep whitespace outside the root element, so each top-level node goes on
      // its own line
      if (aChild.getNodeType () != Node.DOCUMENT_TYPE_NODE)
      {
        try
        {
          aTransformer.transform (new DOMSource (aChild), new StreamResult (aOS));
        }
        catch (final TransformerException ex)
        {
          throw new IOException ("Failed to serialise the XML document", ex);
        }
        aOS.write (NEWLINE);
      }
    }
    aOS.flush ();
  }

  /**
   * Serialise a document to a byte array.
   *
   * @param aDoc
   *        The document to write. May not be <code>null</code>.
   * @return The UTF-8 encoded document. Never <code>null</code>.
   */
  public static byte @NonNull [] getAsBytes (@NonNull final Document aDoc)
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
    return new String (getAsBytes (aDoc), StandardCharsets.UTF_8);
  }
}
