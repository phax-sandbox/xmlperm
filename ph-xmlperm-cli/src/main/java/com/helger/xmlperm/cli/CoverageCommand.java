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
import java.nio.file.Files;
import java.util.Locale;
import java.util.concurrent.Callable;

import org.jspecify.annotations.NonNull;

import com.helger.base.log.ILogHandler;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.io.resource.FileSystemResource;
import com.helger.phoxtrot.xsd.XsdInvalidException;
import com.helger.phoxtrot.xsd.XsdUnsupportedException;
import com.helger.schematron.model.PSSchema;
import com.helger.xmlperm.core.XmlPermSerializer;
import com.helger.xmlperm.coverage.XmlPermCoverageGenerator;
import com.helger.xmlperm.coverage.XmlPermCoverageResult;
import com.helger.xmlperm.schematron.XmlPermSchematronValidator;
import com.helger.xmlperm.schematron.coverage.ESchematronCoverageStatus;
import com.helger.xmlperm.schematron.coverage.SchematronAssertCoverage;
import com.helger.xmlperm.schematron.coverage.XmlPermSchematronCoverageGenerator;
import com.helger.xmlperm.schematron.coverage.XmlPermSchematronCoverageResult;
import com.helger.xmlperm.schematron.coverage.XmlPermSchematronRules;
import com.helger.xmlperm.xsd.XmlPermXsdValidator;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Spec;

/**
 * The command <code>coverage</code>: write the input with the mutation declarations that cover the
 * checks of an XML Schema.
 *
 * @author Philip Helger
 */
@Command (name = "coverage",
          mixinStandardHelpOptions = true,
          description = { "Write a copy of a (valid) input with the mutation declarations that cover the checks of an XML Schema: occurrences, nillable, fixed and default values, value spaces of the simple types and required attributes.",
                          "With --sch the rules of the Schematrons are covered too: the declarations get the IDs of the rules that must fire (or must not fire), each confirmed by running the Schematron, and the coverage of every rule is listed.",
                          "The result can be passed to 'generate' or 'check' with the same --xsd (and --sch)." })
public final class CoverageCommand implements Callable <Integer>
{
  /** The model of this command. Injected by picocli. */
  @Spec
  CommandSpec m_aSpec;

  /** The logging options <code>-v</code> and <code>-q</code>. */
  @Mixin
  CliLogOptions m_aLogOptions;

  /** The XML Schema options. */
  @Mixin
  CliXsdOptions m_aXsdOptions;

  /** The Schematron options. */
  @Mixin
  CliSchematronOptions m_aSchOptions;

  /** The output file. */
  @Option (names = { "-o", "--output" }, required = true, paramLabel = "FILE", description = "The file to write the input with the declarations to.")
  File m_aOutputFile;

  /** The input. */
  @Parameters (paramLabel = "FILE", arity = "1", description = "The XML document to cover.")
  File m_aInputFile;

  /** Constructor. Called by picocli. */
  public CoverageCommand ()
  {}

  private static void _logCoverage (@NonNull final ILogHandler aLog, @NonNull final XmlPermSchematronCoverageResult aResult)
  {
    final StringBuilder aSB = new StringBuilder ("Schematron coverage of ").append (aResult.asserts ().size ()).append (" rule(s):");
    for (final ESchematronCoverageStatus eStatus : ESchematronCoverageStatus.values ())
      aSB.append (' ').append (eStatus.name ().toLowerCase (Locale.ROOT).replace ('_', ' ')).append (' ').append (aResult.getCount (eStatus)).append (',');
    aSB.setLength (aSB.length () - 1);
    aLog.info (aSB.toString ());
    for (final SchematronAssertCoverage aAssert : aResult.asserts ())
      aLog.debug ("  " +
                  (aAssert.id () == null ? "(no ID)" : aAssert.id ()) +
                  ": " +
                  aAssert.status ().name ().toLowerCase (Locale.ROOT).replace ('_', ' ') +
                  (aAssert.documents () > 0 ? " by " + aAssert.documents () + " document(s)" : "") +
                  (aAssert.detail () == null ? "" : " - " + aAssert.detail ()));
  }

  @NonNull
  private Integer _coverSchematron (@NonNull final ILogHandler aLog,
                                    @NonNull final XmlPermXsdValidator aValidator,
                                    @NonNull final ICommonsList <String> aSchemaNames) throws IOException
  {
    // The rules are analysed, so the Schematron source is needed
    if (m_aSchOptions.isXsltProvided ())
      throw new ParameterException (m_aSpec.commandLine (), "The command 'coverage' needs the Schematron files (--sch), not --sch-xslt");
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
    final ICommonsList <PSSchema> aRules = new CommonsArrayList <> ();
    for (final File aFile : m_aSchOptions.getAllSchFiles ())
    {
      final PSSchema aSchema = XmlPermSchematronRules.read (new FileSystemResource (aFile), aLog::error);
      if (aSchema == null)
        return Integer.valueOf (XmlPermCli.EXIT_ERROR);
      aRules.add (aSchema);
    }

    final XmlPermSchematronCoverageResult aResult = new XmlPermSchematronCoverageGenerator (aValidator.getSchema (),
                                                                                           aSchemaNames,
                                                                                           aRules,
                                                                                           aSchValidator).generate (Files.readAllBytes (m_aInputFile.toPath ()),
                                                                                                                    m_aInputFile.getPath ());
    CliHelper.logErrors (aLog, aResult.errors ());
    if (aResult.document () == null)
    {
      aLog.error ("The input '" + m_aInputFile.getPath () + "' cannot be covered");
      return Integer.valueOf (XmlPermCli.EXIT_FAILURE);
    }
    Files.write (m_aOutputFile.toPath (), XmlPermSerializer.getAsBytes (aResult.document ()));
    _logCoverage (aLog, aResult);
    aLog.info ("Wrote '" + m_aOutputFile.getPath () + "'");
    return Integer.valueOf (XmlPermCli.EXIT_OK);
  }

  /**
   * Create the declarations.
   *
   * @return {@link XmlPermCli#EXIT_OK}, {@link XmlPermCli#EXIT_FAILURE} if the input cannot be read,
   *         or {@link XmlPermCli#EXIT_ERROR} if the schema cannot be used.
   * @throws IOException
   *         if reading or writing fails
   */
  public Integer call () throws IOException
  {
    final ILogHandler aLog = m_aLogOptions.createLogHandler (m_aSpec, false);
    if (!m_aXsdOptions.isValidationRequested ())
      throw new ParameterException (m_aSpec.commandLine (), "The command 'coverage' requires --xsd");
    CliHelper.checkInputFile (m_aSpec, m_aInputFile);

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

    final ICommonsList <String> aSchemaNames = m_aXsdOptions.getAllXsdFiles ().getAllMapped (File::getName);
    if (m_aSchOptions.isValidationRequested ())
      return _coverSchematron (aLog, aValidator, aSchemaNames);

    final XmlPermCoverageResult aResult = new XmlPermCoverageGenerator (aValidator.getSchema (), aSchemaNames).generate (Files.readAllBytes (m_aInputFile.toPath ()),
                                                                                                           m_aInputFile.getPath ());
    CliHelper.logErrors (aLog, aResult.errors ());
    if (aResult.document () == null)
    {
      aLog.error ("The input '" + m_aInputFile.getPath () + "' cannot be read");
      return Integer.valueOf (XmlPermCli.EXIT_FAILURE);
    }
    Files.write (m_aOutputFile.toPath (), XmlPermSerializer.getAsBytes (aResult.document ()));
    aLog.info ("Wrote '" + m_aOutputFile.getPath () + "' with " + aResult.declarations ().size () + " declaration(s)");
    return Integer.valueOf (XmlPermCli.EXIT_OK);
  }
}
