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
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.schematron.ISchematronResource;
import com.helger.schematron.sch.SchematronResourceSCH;
import com.helger.schematron.schxslt2.xslt.SchematronResourceSchXslt2;
import com.helger.schematron.xslt.SchematronResourceXSLT;
import com.helger.xmlperm.report.XmlPermReport;
import com.helger.xmlperm.schematron.XmlPermSchematronValidator;

import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;

/**
 * The options for the Schematron validation. The client converts Schematron files with SchXslt2 or
 * the ISO skeleton and runs them with phoxtrot; precompiled XSLT files are run directly.
 *
 * @author Philip Helger
 */
final class CliSchematronOptions
{
  static final String CONVERTER_SCHXSLT2 = "schxslt2";
  static final String CONVERTER_ISO = "iso";
  static final String CONVERTER_XSLT = "xslt";

  /** The Schematron files. */
  @Option (names = "--sch",
           paramLabel = "FILE",
           description = { "The Schematron. 'generate' and 'check' validate every created document against it and compare the fired rules with the declared expectations (schematron-valid, schematron-invalid); 'coverage' derives the rule claims from it.",
                           "May be repeated." })
  List <File> m_aSchFiles;

  /** The converter of the Schematron files. */
  @Option (names = "--sch-converter",
           paramLabel = "CONVERTER",
           description = "How Schematron files are converted to XSLT: " + CONVERTER_SCHXSLT2 + " (default) or " + CONVERTER_ISO + " (ISO skeleton).")
  String m_sConverter = CONVERTER_SCHXSLT2;

  /** Precompiled XSLT files. */
  @Option (names = "--sch-xslt",
           paramLabel = "FILE",
           description = { "Like --sch, but with a Schematron already converted to XSLT.", "May be repeated." })
  List <File> m_aXsltFiles;

  /** Constructor. Called by picocli. */
  CliSchematronOptions ()
  {}

  private boolean _hasSch ()
  {
    return m_aSchFiles != null && !m_aSchFiles.isEmpty ();
  }

  private boolean _hasXslt ()
  {
    return m_aXsltFiles != null && !m_aXsltFiles.isEmpty ();
  }

  /**
   * @return <code>true</code> if a precompiled XSLT is provided (<code>--sch-xslt</code>).
   */
  boolean isXsltProvided ()
  {
    return _hasXslt ();
  }

  /**
   * @return The Schematron files of <code>--sch</code>. Never <code>null</code> but maybe empty.
   */
  @NonNull
  ICommonsList <File> getAllSchFiles ()
  {
    return _hasSch () ? new CommonsArrayList <> (m_aSchFiles) : new CommonsArrayList <> ();
  }

  /**
   * @return <code>true</code> if at least one Schematron is provided.
   */
  boolean isValidationRequested ()
  {
    return _hasSch () || _hasXslt ();
  }

  /**
   * @return The Schematron settings for the report, <code>null</code> if no validation is requested.
   */
  XmlPermReport.@Nullable SchematronSettings getReportSettings ()
  {
    if (!isValidationRequested ())
      return null;
    final ICommonsList <String> aFiles = new CommonsArrayList <> ();
    if (_hasSch ())
      for (final File aFile : m_aSchFiles)
        aFiles.add (aFile.getPath ());
    if (_hasXslt ())
      for (final File aFile : m_aXsltFiles)
        aFiles.add (aFile.getPath ());
    final String sConverter = _hasSch () ? _hasXslt () ? m_sConverter + "," + CONVERTER_XSLT : m_sConverter : CONVERTER_XSLT;
    return new XmlPermReport.SchematronSettings (aFiles, sConverter);
  }

  /**
   * Create the validator, if Schematrons are provided.
   *
   * @param aSpec
   *        The command, for usage errors. May not be <code>null</code>.
   * @return The validator, or <code>null</code> if no Schematron is provided.
   * @throws ParameterException
   *         if a file does not exist or the converter is unknown
   * @throws IllegalStateException
   *         if a Schematron cannot be used
   */
  @Nullable
  XmlPermSchematronValidator createValidator (@NonNull final CommandSpec aSpec)
  {
    if (!isValidationRequested ())
      return null;
    if (!CONVERTER_SCHXSLT2.equals (m_sConverter) && !CONVERTER_ISO.equals (m_sConverter))
      throw new ParameterException (aSpec.commandLine (),
                                    "The Schematron converter '" + m_sConverter + "' is not supported - use " + CONVERTER_SCHXSLT2 + " or " + CONVERTER_ISO);

    final ICommonsList <ISchematronResource> aResources = new CommonsArrayList <> ();
    if (_hasSch ())
      for (final File aFile : m_aSchFiles)
      {
        CliHelper.checkInputFile (aSpec, aFile);
        aResources.add (CONVERTER_ISO.equals (m_sConverter) ? SchematronResourceSCH.builderFromFile (aFile).build ()
                                                            : SchematronResourceSchXslt2.builderFromFile (aFile).build ());
      }
    if (_hasXslt ())
      for (final File aFile : m_aXsltFiles)
      {
        CliHelper.checkInputFile (aSpec, aFile);
        aResources.add (SchematronResourceXSLT.builderFromFile (aFile).build ());
      }
    for (final ISchematronResource aResource : aResources)
      if (!aResource.isValidSchematron ())
        throw new IllegalStateException ("The Schematron '" + aResource.getID () + "' is not valid or cannot be converted");
    return new XmlPermSchematronValidator (aResources);
  }
}
