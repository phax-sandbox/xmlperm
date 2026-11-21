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
package com.helger.xmlperm.genericode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.IError;
import com.helger.unittestext.SPITestHelper;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermEngine;
import com.helger.xmlperm.core.XmlPermSettings;

/**
 * Test class for class {@link GenericodeCodeListLoader} and its use by the enumeration mutator.
 *
 * @author Philip Helger
 */
public final class GenericodeCodeListLoaderTest
{
  private static final Path CODE_LIST = Path.of ("src/test/resources/external/currency.gc");

  @Rule
  public final TemporaryFolder m_aTempFolder = new TemporaryFolder ();

  @NonNull
  private static ICommonsList <String> _errors (@NonNull final XmlPermAnalysis aAnalysis)
  {
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    for (final IError aError : aAnalysis.getErrorList ())
      if (aError.isError ())
        ret.add (aError.getErrorText (Locale.ROOT));
    return ret;
  }

  @Test
  public void testSPI () throws Exception
  {
    SPITestHelper.testIfAllSPIImplementationsAreValid ();
  }

  @Test
  public void testLoader ()
  {
    final ICommonsList <String> aErrors = new CommonsArrayList <> ();
    final GenericodeCodeListLoader aLoader = new GenericodeCodeListLoader ();
    // The first key column, or a given one
    assertEquals (new CommonsArrayList <> ("EUR", "USD", "GBP"), aLoader.loadCodes (CODE_LIST, null, aErrors::add));
    assertEquals (new CommonsArrayList <> ("Euro", "US Dollar", "Pound Sterling"), aLoader.loadCodes (CODE_LIST, "name", aErrors::add));
    assertTrue (aErrors.toString (), aErrors.isEmpty ());

    assertNull (aLoader.loadCodes (CODE_LIST, "symbol", aErrors::add));
    assertTrue (aErrors.toString (), aErrors.getLastOrNull ().contains ("has no column 'symbol'"));
  }

  @Test
  public void testEnumerationFromFile () throws Exception
  {
    // input.xml in a folder, the code list in a subfolder
    final File aDir = m_aTempFolder.newFolder ("in");
    Files.createDirectories (aDir.toPath ().resolve ("codelists"));
    Files.copy (CODE_LIST, aDir.toPath ().resolve ("codelists/currency.gc"));
    Files.copy (CODE_LIST, m_aTempFolder.getRoot ().toPath ().resolve ("outside.gc"));
    final Path aInput = aDir.toPath ().resolve ("input.xml");

    final XmlPermEngine aEngine = new XmlPermEngine ();
    Files.writeString (aInput,
                       "<r><?xmute mutator=\"enumeration\" genericode=\"codelists/currency.gc\" mode=\"valid\"?><c>EUR</c></r>",
                       StandardCharsets.UTF_8);
    final XmlPermAnalysis aAnalysis = aEngine.analyze (aInput);
    assertFalse (aAnalysis.getErrorList ().toString (), aAnalysis.hasErrors ());
    // USD and GBP
    assertEquals (2, aAnalysis.getTotalVariantCount ());

    // Outside of the input folder: refused
    Files.writeString (aInput, "<r><?xmute mutator=\"enumeration\" genericode=\"../outside.gc\"?><c>EUR</c></r>", StandardCharsets.UTF_8);
    assertTrue (_errors (aEngine.analyze (aInput)).getFirstOrNull ().contains ("is outside of the allowed folders"));
    // An absolute path is also refused outside of the folders
    final String sAbsolute = m_aTempFolder.getRoot ().toPath ().resolve ("outside.gc").toString ();
    Files.writeString (aInput, "<r><?xmute mutator=\"enumeration\" genericode=\"" + sAbsolute + "\"?><c>EUR</c></r>", StandardCharsets.UTF_8);
    assertTrue (_errors (aEngine.analyze (aInput)).getFirstOrNull ().contains ("is outside of the allowed folders"));
    // ... unless that folder is configured as resource folder
    final XmlPermEngine aEngine2 = new XmlPermEngine (new XmlPermSettings ().addResourceDirectory (m_aTempFolder.getRoot ().toPath ()));
    assertFalse (aEngine2.analyze (aInput).hasErrors ());

    // Bytes without a folder: no file access
    final byte [] aBytes = "<r><?xmute mutator=\"enumeration\" genericode=\"currency.gc\"?><c>EUR</c></r>".getBytes (StandardCharsets.UTF_8);
    assertTrue (_errors (aEngine.analyze (aBytes, "bytes")).getFirstOrNull ().contains ("the input has no folder and no resource folder is configured"));
    // Not found
    Files.writeString (aInput, "<r><?xmute mutator=\"enumeration\" genericode=\"missing.gc\"?><c>EUR</c></r>", StandardCharsets.UTF_8);
    assertTrue (_errors (aEngine.analyze (aInput)).getFirstOrNull ().contains ("was not found in the allowed folders"));
  }
}
