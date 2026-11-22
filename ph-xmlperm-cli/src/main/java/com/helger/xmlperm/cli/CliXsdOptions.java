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
package com.helger.xmlperm.cli;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.phoxtrot.xpath.context.EXsdVersion;
import com.helger.xmlperm.xsd.XmlPermXsdValidator;

import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;

/**
 * The options for the optional XML Schema validation of the created documents.
 *
 * @author Philip Helger
 */
final class CliXsdOptions
{
  /** The schema documents; empty if no validation is requested. */
  @Option (names = "--xsd",
           paramLabel = "FILE",
           description = { "The XML Schema. 'generate' and 'check' validate every created document against it and compare the result with the declared expectation (schema-valid, schema-invalid); 'coverage' derives the declarations from it.",
                           "May be repeated for schemas with several entry documents." })
  List <File> m_aXsdFiles;

  /** The XSD version. */
  @Option (names = "--xsd-version",
           paramLabel = "VERSION",
           description = "The XML Schema version: 1.0 or 1.1 (default: ${DEFAULT-VALUE}).")
  String m_sXsdVersion = EXsdVersion.V10.getID ();

  /** Constructor. Called by picocli. */
  CliXsdOptions ()
  {}

  /**
   * @return <code>true</code> if at least one schema file is provided.
   */
  boolean isValidationRequested ()
  {
    return m_aXsdFiles != null && !m_aXsdFiles.isEmpty ();
  }

  /**
   * @return The provided schema files. Never <code>null</code> but maybe empty.
   */
  @NonNull
  ICommonsList <File> getAllXsdFiles ()
  {
    return new CommonsArrayList <> (m_aXsdFiles);
  }

  /**
   * Compile the schema, if one is provided.
   *
   * @param aSpec
   *        The command, for usage errors. May not be <code>null</code>.
   * @return The validator, or <code>null</code> if no schema is provided.
   * @throws ParameterException
   *         if a schema file does not exist or the version is unknown
   * @throws IOException
   *         if a schema file cannot be read
   */
  @Nullable
  XmlPermXsdValidator createValidator (@NonNull final CommandSpec aSpec) throws IOException
  {
    if (!isValidationRequested ())
      return null;

    final EXsdVersion eVersion = EXsdVersion.getFromIDOrNull (m_sXsdVersion);
    if (eVersion == null)
      throw new ParameterException (aSpec.commandLine (),
                                    "The XML Schema version '" + m_sXsdVersion + "' is not supported - use 1.0 or 1.1");

    final ICommonsList <Path> aPaths = new CommonsArrayList <> ();
    for (final File aFile : m_aXsdFiles)
    {
      CliHelper.checkInputFile (aSpec, aFile);
      aPaths.add (aFile.toPath ());
    }
    return XmlPermXsdValidator.createFromFiles (aPaths, eVersion);
  }
}
