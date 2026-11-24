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
import java.util.concurrent.Callable;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.base.log.ILogHandler;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.io.file.FilenameHelper;
import com.helger.phoxtrot.xsd.XsdInvalidException;
import com.helger.phoxtrot.xsd.XsdUnsupportedException;
import com.helger.xmlperm.core.XmlPermEngine;
import com.helger.xmlperm.core.XmlPermSettings;
import com.helger.xmlperm.report.XmlPermReport;
import com.helger.xmlperm.schematron.XmlPermSchematronValidator;
import com.helger.xmlperm.xsd.XmlPermXPath31Evaluator;
import com.helger.xmlperm.xsd.XmlPermXsdTypeSource;
import com.helger.xmlperm.xsd.XmlPermXsdValidator;

import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

/**
 * Base class of the commands that process input documents: analyse each input, create its documents
 * if they are written or validated, and log the findings.
 *
 * @author Philip Helger
 */
abstract class AbstractInputCommand implements Callable <Integer>
{
  /** The model of this command, for the output streams and usage errors. Injected by picocli. */
  @Spec
  CommandSpec m_aSpec;

  /** The logging options <code>-v</code> and <code>-q</code>. */
  @Mixin
  CliLogOptions m_aLogOptions;

  /** The options that control which documents are created. */
  @Mixin
  CliEngineOptions m_aEngineOptions;

  /** The optional XML Schema validation. */
  @Mixin
  CliXsdOptions m_aXsdOptions;

  @Mixin
  CliSchematronOptions m_aSchOptions;

  /** The number of validation threads. */
  @Option (names = "--threads",
           paramLabel = "N",
           defaultValue = "" + InputProcessor.DEFAULT_THREADS,
           description = "The number of threads that validate the created documents (default: ${DEFAULT-VALUE}); 1 validates them one after another. The output does not depend on it.")
  int m_nThreads;

  /** The input documents. */
  @Parameters (paramLabel = "FILE", arity = "1..*", description = "The XML documents with mutation declarations.")
  List <File> m_aFiles;

  /** Constructor. Called by picocli. */
  AbstractInputCommand ()
  {}

  /**
   * @param aFile
   *        The input file. May not be <code>null</code>.
   * @return The base name of the documents created from the input: its file name without extension.
   *         Never <code>null</code>.
   */
  @NonNull
  static String getBaseName (@NonNull final File aFile)
  {
    return FilenameHelper.getWithoutExtension (aFile.getName ());
  }

  /**
   * Check the arguments beyond what picocli checks. Called after the input files were checked.
   *
   * @throws picocli.CommandLine.ParameterException
   *         if an argument is invalid
   */
  protected abstract void checkArguments ();

  /**
   * @return <code>true</code> to log each declaration with its variant count.
   */
  protected abstract boolean isListDeclarations ();

  /**
   * Prepare the output directory.
   *
   * @param aLog
   *        The log handler. May not be <code>null</code>.
   * @return The existing directory to write the documents to, or <code>null</code> to not write
   *         them.
   * @throws IOException
   *         if the directory cannot be created
   */
  @Nullable
  protected abstract Path prepareOutputDir (@NonNull ILogHandler aLog) throws IOException;

  /**
   * Called after all inputs were processed.
   *
   * @param aLog
   *        The log handler. May not be <code>null</code>.
   * @param aReport
   *        The report of the run. May not be <code>null</code>.
   * @throws IOException
   *         if writing fails
   */
  protected abstract void onFinished (@NonNull ILogHandler aLog, @NonNull XmlPermReport aReport) throws IOException;

  /**
   * Process all inputs.
   *
   * @return {@link XmlPermCli#EXIT_OK} on success, {@link XmlPermCli#EXIT_FAILURE} if an input has
   *         errors or a document does not meet its XML Schema expectation, and
   *         {@link XmlPermCli#EXIT_ERROR} if the XML Schema cannot be used.
   * @throws Exception
   *         On technical errors
   */
  public final Integer call () throws Exception
  {
    final ILogHandler aLog = m_aLogOptions.createLogHandler (m_aSpec, false);
    for (final File aFile : m_aFiles)
      CliHelper.checkInputFile (m_aSpec, aFile);
    checkArguments ();
    if (m_nThreads < 1)
      throw new ParameterException (m_aSpec.commandLine (), "The value of --threads must be greater than 0");
    // XPath 3.1 is always available in the client
    final XmlPermSettings aSettings = m_aEngineOptions.createSettings (m_aSpec)
                                                      .setXPath31Evaluator (new XmlPermXPath31Evaluator ());

    final XmlPermXsdValidator aValidator;
    try
    {
      aValidator = m_aXsdOptions.createValidator (m_aSpec);
    }
    catch (final XsdInvalidException | XsdUnsupportedException ex)
    {
      aLog.error ("The XML Schema cannot be used: " + ex.getMessage ());
      return Integer.valueOf (XmlPermCli.EXIT_ERROR);
    }
    final XmlPermSchematronValidator aSchValidator;
    try
    {
      aSchValidator = m_aSchOptions.createValidator (m_aSpec);
    }
    catch (final IllegalStateException ex)
    {
      aLog.error (ex.getMessage ());
      return Integer.valueOf (XmlPermCli.EXIT_ERROR);
    }
    // The schema also provides the types of the targets, e.g. the bounds for the number mutator
    if (aValidator != null)
      aSettings.setSchemaTypeSource (new XmlPermXsdTypeSource (aValidator.getSchema ()));

    try (final InputProcessor aProcessor = new InputProcessor (aLog,
                                                               new XmlPermEngine (aSettings),
                                                               aValidator,
                                                               aSchValidator,
                                                               prepareOutputDir (aLog),
                                                               isListDeclarations (),
                                                               m_nThreads))
    {
      final XmlPermReport.Schema aSchema;
      if (m_aXsdOptions.isValidationRequested ())
      {
        final ICommonsList <String> aXsdFiles = new CommonsArrayList <> ();
        for (final File aXsdFile : m_aXsdOptions.getAllXsdFiles ())
          aXsdFiles.add (aXsdFile.getPath ());
        aSchema = new XmlPermReport.Schema (aXsdFiles, m_aXsdOptions.m_sXsdVersion);
      }
      else
        aSchema = null;
      final XmlPermReport aReport = new XmlPermReport (XmlPermReport.Settings.of (aSettings,
                                                                                  aSchema,
                                                                                  m_aSchOptions.getReportSettings ()));
      try
      {
        for (final File aFile : m_aFiles)
          aReport.addInput (aProcessor.process (aFile, getBaseName (aFile)));
      }
      finally
      {
        // Close before the callback is called
        aProcessor.close ();
      }

      onFinished (aLog, aReport);
      return Integer.valueOf (aProcessor.hasFailures () ? XmlPermCli.EXIT_FAILURE : XmlPermCli.EXIT_OK);
    }
  }
}
