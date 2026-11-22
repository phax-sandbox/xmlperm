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

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.Document;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.io.stream.StreamHelper;
import com.helger.xml.XMLFactory;
import com.helger.xml.serialize.read.IDOMReaderSettings;

/**
 * Parses XML with one {@link DocumentBuilder} per thread, created once from a factory configured
 * like ph-commons <code>DOMReader</code> does it: {@link XMLFactory#createDefaultDocumentBuilderFactory()}
 * plus the settings. <code>DOMReader</code> creates a new factory and builder for every document
 * whose settings differ from the defaults, which costs more than parsing a small document.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class XmlPermDocumentBuilderCache
{
  private final DocumentBuilderFactory m_aDBF;
  private final ThreadLocal <DocumentBuilder> m_aBuilders;

  /**
   * Constructor
   *
   * @param aSettings
   *        The settings applied to the factory. Its error handler and entity resolver are not used.
   *        May not be <code>null</code>.
   */
  public XmlPermDocumentBuilderCache (@NonNull final IDOMReaderSettings aSettings)
  {
    m_aDBF = XMLFactory.createDefaultDocumentBuilderFactory ();
    aSettings.applyToDocumentBuilderFactory (m_aDBF);
    m_aBuilders = ThreadLocal.withInitial (this::_createBuilder);
  }

  @NonNull
  private DocumentBuilder _createBuilder ()
  {
    // A DocumentBuilderFactory is not guaranteed to be thread-safe
    synchronized (m_aDBF)
    {
      try
      {
        return m_aDBF.newDocumentBuilder ();
      }
      catch (final ParserConfigurationException ex)
      {
        throw new IllegalStateException ("Failed to create a DocumentBuilder", ex);
      }
    }
  }

  /**
   * Parse a document with the builder of the current thread. The input source streams are closed.
   *
   * @param aIS
   *        The input source. May not be <code>null</code>.
   * @param aErrorHdl
   *        The error handler. May not be <code>null</code>.
   * @return The document. Never <code>null</code>.
   * @throws SAXException
   *         if the document is not well-formed
   * @throws IOException
   *         if reading fails
   */
  @NonNull
  public Document parse (@NonNull final InputSource aIS, @NonNull final ErrorHandler aErrorHdl) throws SAXException,
                                                                                                IOException
  {
    final DocumentBuilder aDB = m_aBuilders.get ();
    aDB.setErrorHandler (aErrorHdl);
    try
    {
      return aDB.parse (aIS);
    }
    finally
    {
      // Drops the error handler and any state of an aborted parse
      aDB.reset ();
      StreamHelper.close (aIS.getByteStream ());
      StreamHelper.close (aIS.getCharacterStream ());
    }
  }
}
