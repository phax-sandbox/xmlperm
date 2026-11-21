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
import com.helger.xmlperm.core.EXPathVersion;
import com.helger.xmlperm.core.XMLPermAnalysis;
import com.helger.xmlperm.core.XMLPermEngine;
import com.helger.xmlperm.core.XMLPermSettings;

/**
 * Test class for class {@link XMLPermXPath31Evaluator}.
 *
 * @author Philip Helger
 */
public final class XMLPermXPath31EvaluatorTest
{
  private static final String DECL = "<?xmlperm xpath-version=\"3.1\"?>";
  private static final String XML_DECL = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n";

  @NonNull
  private static XMLPermEngine _engine ()
  {
    return new XMLPermEngine (new XMLPermSettings ().setXPath31Evaluator (new XMLPermXPath31Evaluator ()));
  }

  @NonNull
  private static ICommonsList <String> _generate (@NonNull final String sXML)
  {
    final XMLPermEngine aEngine = _engine ();
    final XMLPermAnalysis aAnalysis = aEngine.analyze (sXML.getBytes (StandardCharsets.UTF_8), "test.xml");
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    assertEquals (EXPathVersion.XPATH_31, aAnalysis.getXPathVersion ());
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    aEngine.generate (aAnalysis, x -> {
      final String s = new String (x.getAsBytes (), StandardCharsets.UTF_8);
      ret.add (s.substring (XML_DECL.length (), s.length () - 1));
    });
    return ret;
  }

  @NonNull
  private static String _singleError (@NonNull final String sXML)
  {
    final ICommonsList <String> aErrors = new CommonsArrayList <> ();
    for (final IError aError : _engine ().analyze (sXML.getBytes (StandardCharsets.UTF_8), "test.xml").getErrorList ())
      if (aError.isError ())
        aErrors.add (aError.getErrorText (Locale.ROOT));
    assertEquals (aErrors.toString (), 1, aErrors.size ());
    return aErrors.getFirstOrNull ();
  }

  @Test
  public void testDefaultNamespace ()
  {
    // Unprefixed element names use the default namespace in scope - not possible with XPath 1.0
    assertEquals (new CommonsArrayList <> ("<r xmlns=\"urn:x\"><a/><b n=\"1\"/></r>"),
                  _generate (DECL + "<r xmlns=\"urn:x\"><?xmute mutator=\"remove\" xpath=\"b[2]\"?><a/><b n=\"1\"/><b n=\"2\"/></r>"));
    // Prefixes in scope still work
    assertEquals (new CommonsArrayList <> ("<p:r xmlns:p=\"urn:p\"><p:a/></p:r>"),
                  _generate (DECL + "<p:r xmlns:p=\"urn:p\"><?xmute mutator=\"remove\" xpath=\"p:b\"?><p:a/><p:b/></p:r>"));
  }

  @NonNull
  private static String _body (@NonNull final String sXPath)
  {
    return "<r><?xmute mutator=\"values\" values=\"X\" xpath=\"" +
           sXPath +
           "\"?><b n=\"1\">1</b><b n=\"20\">2</b><b n=\"x\">3</b></r>";
  }

  @Test
  public void testXPath31Features ()
  {
    // Typed comparison of a castable attribute
    assertEquals (new CommonsArrayList <> ("<r><b n=\"1\">1</b><b n=\"20\">X</b><b n=\"x\">3</b></r>"),
                  _generate (DECL + _body ("b[@n castable as xs:integer][xs:integer(@n) gt 10]")));
    // let, the variable $pi and attributes as targets
    assertEquals (new CommonsArrayList <> ("<r><b n=\"1\">X</b><b n=\"20\">2</b><b n=\"x\">3</b></r>"),
                  _generate (DECL + _body ("let $f := $pi/following-sibling::*[1] return $f")));
    assertEquals (new CommonsArrayList <> ("<r><b n=\"X\">1</b><b n=\"20\">2</b><b n=\"x\">3</b></r>"),
                  _generate (DECL + _body ("(//@n)[1]")));
  }

  @Test
  public void testErrors ()
  {
    assertTrue (_singleError (DECL + "<r><?xmute mutator=\"remove\" xpath=\"count(//b)\"?><b/></r>").contains ("returns an item that is not a node"));
    assertTrue (_singleError (DECL + "<r><?xmute mutator=\"remove\" xpath=\"b[\"?><b/></r>").contains ("Failed to evaluate the XPath 3.1 expression"));
    // No resources can be read
    assertTrue (_singleError (DECL + "<r><?xmute mutator=\"remove\" xpath=\"doc('file:///etc/hosts')/*\"?><b/></r>").contains ("Failed to evaluate"));
  }
}
