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
import org.xml.sax.InputSource;

import com.helger.annotation.concurrent.Immutable;
import com.helger.diagnostics.error.SingleError;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.xml.EXMLParserFeature;
import com.helger.xml.sax.CollectingSAXErrorHandler;
import com.helger.xml.serialize.read.DOMReaderSettings;

/**
 * Reads XML documents into a DOM that keeps everything XMLPerm needs: namespaces, comments,
 * processing instructions, and CDATA sections as separate nodes. A DOCTYPE is not allowed, so no
 * external entities or DTDs are ever loaded.
 *
 * @author Philip Helger
 */
@Immutable
public final class XmlPermDomReader
{
  private static final XmlPermDocumentBuilderCache BUILDERS = new XmlPermDocumentBuilderCache (new DOMReaderSettings ().setNamespaceAware (true)
                                                                                                                  // Keep CDATA sections separate
                                                                                                                  .setCoalescing (false)
                                                                                                                  .setIgnoringComments (false)
                                                                                                                  .setIgnoringElementContentWhitespace (false)
                                                                                                                  .setFeatureValue (EXMLParserFeature.DISALLOW_DOCTYPE_DECL,
                                                                                                                                    true));

  private XmlPermDomReader ()
  {}

  /**
   * Parse an XML document.
   *
   * @param aIS
   *        The input source to read. May not be <code>null</code>. Its system ID is used as the
   *        resource ID of error locations.
   * @param aErrorList
   *        The error list that receives all parse errors. May not be <code>null</code>.
   * @return The parsed document or <code>null</code> if it is not well-formed.
   */
  @Nullable
  public static Document read (@NonNull final InputSource aIS, @NonNull final ErrorList aErrorList)
  {
    final CollectingSAXErrorHandler aErrorHdl = new CollectingSAXErrorHandler ();
    Document ret = null;
    Exception aException = null;
    try
    {
      ret = BUILDERS.parse (aIS, aErrorHdl);
    }
    catch (final Exception ex)
    {
      aException = ex;
    }
    aErrorList.addAll (aErrorHdl.getErrorList ());
    if (aErrorHdl.containsAtLeastOneError ())
      return null;
    if (ret == null)
    {
      // E.g. an I/O error - not reported via the error handler
      aErrorList.add (SingleError.builderError ()
                                 .errorText ("Failed to read the XML document" +
                                             (aException != null ? ": " + aException.getMessage () : ""))
                                 .linkedException (aException)
                                 .build ());
    }
    return ret;
  }
}
