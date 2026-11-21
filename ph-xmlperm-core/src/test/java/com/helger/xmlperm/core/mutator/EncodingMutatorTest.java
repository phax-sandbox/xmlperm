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
package com.helger.xmlperm.core.mutator;

import static com.helger.xmlperm.core.XmlPermTestHelper.assertSingleError;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.w3c.dom.Document;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.xml.sax.InputSourceFactory;
import com.helger.xmlperm.core.MutationResult;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermDomReader;
import com.helger.xmlperm.core.XmlPermEngine;
import com.helger.xmlperm.core.XmlPermSerializer;
import com.helger.xmlperm.core.XmlPermSettings;
import com.helger.xmlperm.core.XmlPermTestHelper;

/**
 * Test class for class {@link EncodingMutator}.
 *
 * @author Philip Helger
 */
public final class EncodingMutatorTest
{
  @NonNull
  private static ICommonsList <MutationResult> _generate (@NonNull final String sXML)
  {
    final XmlPermAnalysis aAnalysis = XmlPermTestHelper.analyze (sXML, new XmlPermSettings ());
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsList <MutationResult> ret = new CommonsArrayList <> ();
    new XmlPermEngine ().generate (aAnalysis, ret::add);
    return ret;
  }

  @NonNull
  private static Document _parse (final byte @NonNull [] aBytes)
  {
    final ErrorList aErrors = new ErrorList ();
    final Document ret = XmlPermDomReader.read (InputSourceFactory.create (aBytes), aErrors);
    assertNotNull (aErrors.toString (), ret);
    return ret;
  }

  @Test
  public void testAll ()
  {
    final ICommonsList <MutationResult> aResults = _generate ("<?xmute mutator=\"encoding\"?><r a=\"\u00E4\">\u20AC</r>");
    assertEquals (6, aResults.size ());
    for (int i = 0; i < aResults.size (); ++i)
    {
      final MutationResult aResult = aResults.get (i);
      final byte [] aBytes = aResult.getAsBytes ();
      final String sName = aResult.getAllAppliedMutations ().getFirstOrNull ().variantName ();
      final Document aDoc = _parse (aBytes);
      final String sText = XmlPermSerializer.getAsString (aBytes, aResult.getDocument ());
      if (i < 5)
      {
        // The content survives the round trip
        assertEquals (sName, "\u00E4", aDoc.getDocumentElement ().getAttribute ("a"));
        assertEquals (sName, "\u20AC", aDoc.getDocumentElement ().getTextContent ());
      }
      switch (i)
      {
        case 0 -> {
          assertArrayEquals (sName, new byte [] { (byte) 0xFE, (byte) 0xFF }, Arrays.copyOf (aBytes, 2));
          assertTrue (sText, sText.startsWith ("<?xml version=\"1.0\" encoding=\"UTF-16\"?>"));
        }
        case 1 -> assertArrayEquals (sName, new byte [] { '<', 0 }, Arrays.copyOf (aBytes, 2));
        case 2 -> assertArrayEquals (sName, new byte [] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF }, Arrays.copyOf (aBytes, 3));
        case 3 -> assertTrue (sText, sText.contains ("a=\"\u00E4\">&#8364;</r>"));
        case 4 -> assertTrue (sText, sText.contains ("a=\"&#228;\">&#8364;</r>"));
        default -> {
          // UTF-8 bytes read as ISO-8859-1: different characters
          assertTrue (new String (aBytes, StandardCharsets.UTF_8).contains ("encoding=\"ISO-8859-1\""));
          assertEquals ("\u00C3\u00A4", aDoc.getDocumentElement ().getAttribute ("a"));
        }
      }
    }
  }

  @Test
  public void testXmlDeclaration ()
  {
    final ICommonsList <String> aTexts = new CommonsArrayList <> ();
    for (final MutationResult aResult : _generate ("<?xmute mutator=\"xml-declaration\"?><r/>"))
      aTexts.add (new String (aResult.getAsBytes (), StandardCharsets.UTF_8));
    assertEquals (new CommonsArrayList <> ("<r/>\n",
                                           "<?xml version=\"1.0\"?>\n<r/>\n",
                                           "<?xml version='1.0' encoding='UTF-8'?>\n<r/>\n",
                                           "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<r/>\n",
                                           "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\n<r/>\n",
                                           "<?xml version=\"1.1\" encoding=\"UTF-8\"?>\n<r/>\n"),
                  aTexts);

    // Combined with an encoding, the declaration names that encoding
    final XmlPermSettings aCombine = new XmlPermSettings ().setCombine (true);
    final XmlPermAnalysis aAnalysis = XmlPermTestHelper.analyze ("<?xmute mutator=\"encoding\" encodings=\"iso-8859-1\"?>" +
                                                                 "<?xmute mutator=\"xml-declaration\"?><r/>",
                                                                 aCombine);
    final ICommonsList <String> aCombined = new CommonsArrayList <> ();
    new XmlPermEngine (aCombine).generate (aAnalysis, x -> aCombined.add (new String (x.getAsBytes (), StandardCharsets.ISO_8859_1)));
    assertEquals ("<?xml version='1.0' encoding='ISO-8859-1'?>\n<r/>\n", aCombined.get (2));
  }

  @Test
  public void testSkipped ()
  {
    // A non-Latin-1 element name: no ISO-8859-1 and US-ASCII; only ASCII: no wrong declaration
    final ICommonsList <MutationResult> aResults = _generate ("<?xmute mutator=\"encoding\"?><r\u03A9/>");
    assertEquals (3 + 1, aResults.size ());
    assertEquals (5, _generate ("<?xmute mutator=\"encoding\"?><r>x</r>").size ());
    assertSingleError ("<r><?xmute mutator=\"encoding\"?><a/></r>", "requires the root element");
  }
}
