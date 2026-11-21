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
package com.helger.xmlperm.xsd;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.IError;
import com.helger.phoxtrot.xpath.context.EXsdVersion;
import com.helger.phoxtrot.xsd.XsdCompileOptions;
import com.helger.phoxtrot.xsd.XsdPatternMatcher;
import com.helger.phoxtrot.xsd.XsdSchema;
import com.helger.phoxtrot.xsd.XsdSchemaSource;
import com.helger.unittestext.SPITestHelper;
import com.helger.xmlperm.core.MutationResult;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermEngine;
import com.helger.xmlperm.core.XmlPermSettings;

/**
 * Test class for class {@link PatternMutator}.
 *
 * @author Philip Helger
 */
public final class PatternMutatorTest
{
  private static final String PREFIX = "<r><a>";
  private static final String SUFFIX = "</a></r>";

  @NonNull
  private static ICommonsList <MutationResult> _generate (@NonNull final XmlPermEngine aEngine,
                                                          @NonNull final String sXML)
  {
    final XmlPermAnalysis aAnalysis = aEngine.analyze (sXML.getBytes (StandardCharsets.UTF_8), "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    final ICommonsList <MutationResult> ret = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, ret::add);
    return ret;
  }

  @NonNull
  private static String _getValue (@NonNull final MutationResult aResult)
  {
    final String s = new String (aResult.getAsBytes (), StandardCharsets.UTF_8).trim ();
    if (s.endsWith ("<r><a/></r>"))
      return "";
    return s.substring (s.indexOf (PREFIX) + PREFIX.length (), s.length () - SUFFIX.length ());
  }

  @Test
  public void testSpi () throws Exception
  {
    SPITestHelper.testIfAllSPIImplementationsAreValid ();
  }

  @Test
  public void testFromParameter ()
  {
    final ICommonsList <MutationResult> aResults = _generate (new XmlPermEngine (),
                                                              "<r><?xmute mutator=\"pattern\" pattern=\"[A-Z]{2}[0-9]+\"?><a>DE1</a></r>");
    final XsdPatternMatcher aMatcher = XsdPatternMatcher.compile ("[A-Z]{2}[0-9]+", EXsdVersion.V10);
    final ICommonsList <String> aMatching = new CommonsArrayList <> ();
    final ICommonsList <String> aViolating = new CommonsArrayList <> ();
    for (final MutationResult aResult : aResults)
    {
      final String sValue = _getValue (aResult);
      final boolean bKnownInvalid = aResult.getAllAppliedMutations ().getFirstOrNull ().knownInvalid ();
      // Every value is verified: known invalid exactly for the values that do not match
      assertTrue (sValue, aMatcher.matches (sValue) != bKnownInvalid);
      (bKnownInvalid ? aViolating : aMatching).add (sValue);
    }
    assertTrue (aMatching.toString (), aMatching.containsAll (new CommonsArrayList <> ("AA0", "AA00000000000")));
    assertEquals (new CommonsArrayList <> ("", "A0", "AAA0", "aa0", "AA", "AAa"), aViolating);

    // Only one kind
    for (final MutationResult aResult : _generate (new XmlPermEngine (),
                                                   "<r><?xmute mutator=\"pattern\" pattern=\"[0-9]{3}\" mode=\"match\"?><a>1</a></r>"))
      assertTrue (aMatcher.toString (), _getValue (aResult).matches ("[0-9]{3}"));
  }

  @Test
  public void testFromSchema ()
  {
    final String sSchema = "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                           "<xs:simpleType name='IBAN'><xs:restriction base='xs:string'>" +
                           "<xs:pattern value='[A-Z]{2}[0-9]{2}[A-Z0-9]{1,30}'/></xs:restriction></xs:simpleType>" +
                           "<xs:simpleType name='DEIBAN'><xs:restriction base='IBAN'>" +
                           "<xs:pattern value='DE.*'/></xs:restriction></xs:simpleType>" +
                           "<xs:element name='r'><xs:complexType><xs:sequence>" +
                           "<xs:element name='a' type='DEIBAN'/>" +
                           "</xs:sequence></xs:complexType></xs:element></xs:schema>";
    final XsdSchema aSchema = XsdSchema.compile (new CommonsArrayList <> (XsdSchemaSource.ofText (sSchema, null)),
                                                 EXsdVersion.V10,
                                                 new XsdCompileOptions ().setKeepDocumentation (true));
    final XmlPermXsdValidator aValidator = new XmlPermXsdValidator (aSchema);
    final XmlPermEngine aEngine = new XmlPermEngine (new XmlPermSettings ().setSchemaTypeSource (new XmlPermXsdTypeSource (aSchema)));
    final ICommonsList <MutationResult> aResults = _generate (aEngine,
                                                              "<r><?xmute mutator=\"pattern\"?><a>DE89370400440532013000</a></r>");
    int nKnownInvalid = 0;
    for (final MutationResult aResult : aResults)
    {
      final XsdCheckResult aCheck = aValidator.check (aResult);
      assertTrue (_getValue (aResult) + ": " + aCheck, aCheck.isExpectationMet ());
      if (aResult.isSchemaExpectationDerived ())
        nKnownInvalid++;
    }
    // Both restriction steps are violated in several ways
    assertTrue (aResults.toString (), nKnownInvalid >= 5);
  }

  @Test
  public void testErrors ()
  {
    for (final String sXML : new String [] { "<r><?xmute mutator=\"pattern\"?><a>x</a></r>",
                                             "<r><?xmute mutator=\"pattern\" pattern=\"a+?\"?><a>x</a></r>" })
    {
      final ICommonsList <String> aErrors = new CommonsArrayList <> ();
      for (final IError aError : new XmlPermEngine ().analyze (sXML.getBytes (StandardCharsets.UTF_8), "t.xml")
                                                     .getErrorList ())
        if (aError.isError ())
          aErrors.add (aError.getErrorText (Locale.ROOT));
      assertEquals (aErrors.toString (), 1, aErrors.size ());
    }
  }
}
