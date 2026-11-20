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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.Immutable;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.IError;

/**
 * Helper methods for tests that run the engine on small inline documents.
 *
 * @author Philip Helger
 */
@Immutable
public final class XMLPermTestHelper
{
  private static final String XML_DECLARATION = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n";

  private XMLPermTestHelper ()
  {}

  /**
   * Analyse a document with the passed settings.
   *
   * @param sXML
   *        The document. May not be <code>null</code>.
   * @param aSettings
   *        The settings. May not be <code>null</code>.
   * @return The analysis. Never <code>null</code>.
   */
  @NonNull
  public static XMLPermAnalysis analyze (@NonNull final String sXML, @NonNull final XMLPermSettings aSettings)
  {
    return new XMLPermEngine (aSettings).analyze (sXML.getBytes (StandardCharsets.UTF_8), "test.xml");
  }

  /**
   * Generate all documents and serialise them. The XML declaration and the final newline, which
   * every result has, are removed to keep the expectations readable.
   *
   * @param sXML
   *        The document. May not be <code>null</code>.
   * @param aSettings
   *        The settings. May not be <code>null</code>.
   * @return The serialised documents. Never <code>null</code>.
   */
  @NonNull
  public static ICommonsList <String> generate (@NonNull final String sXML, @NonNull final XMLPermSettings aSettings)
  {
    final XMLPermAnalysis aAnalysis = analyze (sXML, aSettings);
    assertTrue (aAnalysis.getErrorList ().toString (), !aAnalysis.hasErrors ());
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    new XMLPermEngine (aSettings).generate (aAnalysis, x -> {
      final String s = new String (x.getAsBytes (), StandardCharsets.UTF_8);
      assertTrue (s, s.startsWith (XML_DECLARATION));
      assertTrue (s, s.endsWith ("\n"));
      ret.add (s.substring (XML_DECLARATION.length (), s.length () - 1));
    });
    return ret;
  }

  /**
   * Generate all documents with default settings.
   *
   * @param sXML
   *        The document. May not be <code>null</code>.
   * @return The serialised documents. Never <code>null</code>.
   * @see #generate(String, XMLPermSettings)
   */
  @NonNull
  public static ICommonsList <String> generate (@NonNull final String sXML)
  {
    return generate (sXML, new XMLPermSettings ());
  }

  /**
   * Assert that the generated documents are exactly the expected ones, in order.
   *
   * @param sXML
   *        The document. May not be <code>null</code>.
   * @param aExpected
   *        The expected serialised documents.
   */
  public static void assertResults (@NonNull final String sXML, @NonNull final String... aExpected)
  {
    assertEquals (new CommonsArrayList <> (aExpected), generate (sXML));
  }

  /**
   * Get the texts of all errors (not warnings) of the analysis.
   *
   * @param sXML
   *        The document. May not be <code>null</code>.
   * @return The error texts. Never <code>null</code>.
   */
  @NonNull
  public static ICommonsList <String> getErrors (@NonNull final String sXML)
  {
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    for (final IError aError : analyze (sXML, new XMLPermSettings ()).getErrorList ())
      if (aError.isError ())
        ret.add (aError.getErrorText (Locale.ROOT));
    return ret;
  }

  /**
   * Assert that the analysis has exactly one error containing the passed text.
   *
   * @param sXML
   *        The document. May not be <code>null</code>.
   * @param sExpectedPart
   *        The expected part of the error text. May not be <code>null</code>.
   */
  public static void assertSingleError (@NonNull final String sXML, @NonNull final String sExpectedPart)
  {
    final ICommonsList <String> aErrors = getErrors (sXML);
    assertEquals (aErrors.toString (), 1, aErrors.size ());
    assertTrue (aErrors.getFirstOrNull (), aErrors.getFirstOrNull ().contains (sExpectedPart));
  }
}
