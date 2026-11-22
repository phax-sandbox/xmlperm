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
import java.util.concurrent.Callable;

import com.helger.base.log.ILogHandler;
import com.helger.phoxtrot.xsd.XsdInvalidException;
import com.helger.phoxtrot.xsd.XsdUnsupportedException;
import com.helger.xmlperm.core.XmlPermSerializer;
import com.helger.xmlperm.coverage.XmlPermCoverageGenerator;
import com.helger.xmlperm.coverage.XmlPermCoverageResult;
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
                          "The result can be passed to 'generate' or 'check' with the same --xsd." })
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

  /** The output file. */
  @Option (names = { "-o", "--output" }, required = true, paramLabel = "FILE", description = "The file to write the input with the declarations to.")
  File m_aOutputFile;

  /** The input. */
  @Parameters (paramLabel = "FILE", arity = "1", description = "The XML document to cover.")
  File m_aInputFile;

  /** Constructor. Called by picocli. */
  public CoverageCommand ()
  {}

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

    final XmlPermCoverageResult aResult = new XmlPermCoverageGenerator (aValidator.getSchema (),
                                                                             m_aXsdOptions.getAllXsdFiles ()
                                                                                          .getAllMapped (File::getName)).generate (Files.readAllBytes (m_aInputFile.toPath ()),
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
