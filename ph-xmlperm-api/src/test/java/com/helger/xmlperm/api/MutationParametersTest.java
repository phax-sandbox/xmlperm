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
package com.helger.xmlperm.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;

/**
 * Test class for class {@link MutationParameters}.
 *
 * @author Philip Helger
 */
public final class MutationParametersTest
{
  @Test
  public void testBasic ()
  {
    final MutationParameters aParams = new MutationParameters ();
    assertTrue (aParams.isEmpty ());
    aParams.add ("Mutator", "values").add ("schema-valid", null).add ("values", "a, b,,c").add ("VALUES", "d");
    assertFalse (aParams.isEmpty ());
    assertTrue (aParams.has ("mutator"));
    assertTrue (aParams.has ("MUTATOR"));
    assertFalse (aParams.has ("xpath"));
    assertFalse (aParams.has (null));
    assertEquals ("values", aParams.getFirst ("mutator"));
    assertNull (aParams.getFirst ("schema-valid"));
    assertTrue (aParams.has ("schema-valid"));
    assertEquals (2, aParams.getCount ("values"));
    assertEquals (new CommonsArrayList <> ("a, b,,c", "d"), aParams.getAll ("values"));
    assertEquals (new CommonsArrayList <> ("a", "b", "c", "d"), aParams.getAllSplit ("values", ",", true));
    assertEquals (new CommonsArrayList <> ("a", " b", "c", "d"), aParams.getAllSplit ("values", ",", false));
    assertEquals (new CommonsArrayList <> ("mutator", "schema-valid", "values"), new CommonsArrayList <> (aParams.getAllKeys ()));
  }
}
