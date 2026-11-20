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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.helger.base.wrapper.Wrapper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.xmlperm.api.MutationParameters;

/**
 * Test class for class {@link DeclarationParser}.
 *
 * @author Philip Helger
 */
public final class DeclarationParserTest
{
  private static MutationParameters _parse (final String sData)
  {
    final MutationParameters ret = DeclarationParser.parse (sData, x -> {
      throw new IllegalStateException (x);
    });
    assertNotNull (ret);
    return ret;
  }

  private static String _parseError (final String sData)
  {
    final Wrapper <String> aError = new Wrapper <> ();
    assertNull (DeclarationParser.parse (sData, aError::set));
    assertTrue (aError.isSet ());
    return aError.get ();
  }

  @Test
  public void testValid ()
  {
    assertTrue (_parse ("").isEmpty ());
    assertTrue (_parse ("  \n ").isEmpty ());

    MutationParameters aParams = _parse ("mutator=\"empty\" schema-valid schematron-invalid=\"BR-1 BR-2\"");
    assertEquals ("empty", aParams.getFirst ("mutator"));
    assertTrue (aParams.has ("schema-valid"));
    assertNull (aParams.getFirst ("schema-valid"));
    assertEquals ("BR-1 BR-2", aParams.getFirst ("schematron-invalid"));

    // Whitespace around '=', single quotes, keys are case insensitive
    aParams = _parse ("\tMutator = 'x' description='say \"hi\"'\n values=\"a='b'\"");
    assertEquals ("x", aParams.getFirst ("mutator"));
    assertEquals ("say \"hi\"", aParams.getFirst ("description"));
    assertEquals ("a='b'", aParams.getFirst ("values"));

    // Empty value and repeated keys
    aParams = _parse ("a=\"\" a=\"1\" b");
    assertEquals (new CommonsArrayList <> ("", "1"), aParams.getAll ("a"));
    assertEquals (2, aParams.getCount ("a"));
    assertEquals (1, aParams.getCount ("b"));

    // Characters that would need escaping in XML are literal in a processing instruction
    assertEquals ("<&amp;>", _parse ("xml=\"<&amp;>\"").getFirst ("xml"));
  }

  @Test
  public void testInvalid ()
  {
    assertTrue (_parseError ("mutator=\"x").contains ("not terminated"));
    assertTrue (_parseError ("mutator=x").contains ("must be enclosed"));
    assertTrue (_parseError ("mutator=").contains ("Missing value"));
    assertTrue (_parseError ("mutator=\"x\"schema-valid").contains ("Expected whitespace"));
    assertTrue (_parseError ("1abc").contains ("Expected a key"));
    assertTrue (_parseError ("a \"x\"").contains ("Expected a key"));
  }
}
