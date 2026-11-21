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

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.phoxtrot.xpath.context.EXsdVersion;
import com.helger.phoxtrot.xsd.XsdCompileOptions;
import com.helger.phoxtrot.xsd.XsdError;
import com.helger.phoxtrot.xsd.XsdInvalidException;
import com.helger.phoxtrot.xsd.XsdSchema;
import com.helger.phoxtrot.xsd.XsdUnsupportedException;
import com.helger.phoxtrot.xsd.XsdValidationResult;
import com.helger.xmlperm.core.EExpectedValidity;
import com.helger.xmlperm.core.MutationResult;
import com.helger.xmlperm.core.XMLPermAnalysis;
import com.helger.xmlperm.core.XMLPermSerializer;

/**
 * Validates generated documents against an XML Schema with the native validator of phoxtrot and
 * compares the outcome with the declared expectations (<code>schema-valid</code>,
 * <code>schema-invalid</code>). The schema is compiled once; an instance can be used for any
 * number of documents and from several threads.
 * <p>
 * The documents are validated in their serialised form, so the verdict applies to exactly what is
 * written to disk.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class XMLPermXsdValidator
{
  private final XsdSchema m_aSchema;

  /**
   * Constructor.
   *
   * @param aSchema
   *        The compiled schema. May not be <code>null</code>.
   */
  public XMLPermXsdValidator (@NonNull final XsdSchema aSchema)
  {
    ValueEnforcer.notNull (aSchema, "Schema");
    m_aSchema = aSchema;
  }

  /**
   * @return The compiled schema. Never <code>null</code>.
   */
  @NonNull
  public XsdSchema getSchema ()
  {
    return m_aSchema;
  }

  /**
   * Validate a serialised document and compare the outcome with an expectation.
   *
   * @param sXML
   *        The serialised document. May not be <code>null</code>.
   * @param eExpected
   *        The expected outcome. May not be <code>null</code>.
   * @return The result. Never <code>null</code>.
   */
  @NonNull
  public XsdCheckResult check (@NonNull final String sXML, @NonNull final EExpectedValidity eExpected)
  {
    ValueEnforcer.notNull (sXML, "XML");
    ValueEnforcer.notNull (eExpected, "Expected");

    try
    {
      final XsdValidationResult aResult = m_aSchema.validateText (sXML);
      return new XsdCheckResult (eExpected,
                                 aResult.valid () ? EXsdVerdict.VALID : EXsdVerdict.INVALID,
                                 new CommonsArrayList <> (aResult.errors ()));
    }
    catch (final XsdUnsupportedException ex)
    {
      // The validator cannot decide - this is neither valid nor invalid
      return new XsdCheckResult (eExpected,
                                 EXsdVerdict.NO_VERDICT,
                                 new CommonsArrayList <> (XsdError.of ("", ex.getMessage ())));
    }
  }

  /**
   * Validate a generated document and compare the outcome with the expectation of its
   * declaration(s) (see {@link MutationResult#getSchemaExpectation()}).
   *
   * @param aResult
   *        The generated document. May not be <code>null</code>.
   * @return The result. Never <code>null</code>.
   */
  @NonNull
  public XsdCheckResult check (@NonNull final MutationResult aResult)
  {
    ValueEnforcer.notNull (aResult, "Result");
    return check (XMLPermSerializer.getAsString (aResult.getDocument ()), aResult.getSchemaExpectation ());
  }

  /**
   * Validate the analysed document without any mutation (but also without the declarations). It
   * is expected to be valid: an invalid base document usually means that the schema does not fit
   * or that the expectations of the declarations are meaningless.
   *
   * @param aAnalysis
   *        The analysis without errors. May not be <code>null</code>.
   * @return The result with the expectation {@link EExpectedValidity#VALID}. Never
   *         <code>null</code>.
   */
  @NonNull
  public XsdCheckResult checkBaseDocument (@NonNull final XMLPermAnalysis aAnalysis)
  {
    ValueEnforcer.notNull (aAnalysis, "Analysis");
    ValueEnforcer.isFalse (aAnalysis.hasErrors (), "The analysis contains errors");
    return check (XMLPermSerializer.getAsString (aAnalysis.getDocument ()), EExpectedValidity.VALID);
  }

  /**
   * Compile schema files and create a validator for them.
   *
   * @param aFiles
   *        The schema documents; the first is the entry document. May neither be
   *        <code>null</code> nor empty.
   * @param eVersion
   *        The XSD version. May not be <code>null</code>.
   * @return The new validator. Never <code>null</code>.
   * @throws IOException
   *         if a schema file cannot be read
   * @throws XsdInvalidException
   *         if the schema is in error
   * @throws XsdUnsupportedException
   *         if the schema uses a construct that is not implemented
   */
  @NonNull
  public static XMLPermXsdValidator createFromFiles (@NonNull final List <Path> aFiles,
                                                    @NonNull final EXsdVersion eVersion) throws IOException
  {
    ValueEnforcer.notEmpty (aFiles, "Files");
    ValueEnforcer.notNull (eVersion, "Version");
    // The sources of the pattern facets are kept, so that the pattern mutator can use them
    return new XMLPermXsdValidator (XsdSchema.compileFiles (aFiles,
                                                            eVersion,
                                                            new XsdCompileOptions ().setKeepDocumentation (true)));
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("Schema", m_aSchema).getToString ();
  }
}
