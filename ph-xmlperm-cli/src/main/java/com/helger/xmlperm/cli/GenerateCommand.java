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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.jspecify.annotations.NonNull;

import com.helger.base.log.ILogHandler;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.xmlperm.report.CXmlPermReport;
import com.helger.xmlperm.report.XmlPermReport;
import com.helger.xmlperm.report.XmlPermReportJsonWriter;
import com.helger.xmlperm.report.XmlPermReportXmlWriter;

import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;

/**
 * The command <code>generate</code>: create the mutated documents of the inputs, write them to a
 * directory together with a manifest, and optionally validate them against an XML Schema.
 *
 * @author Philip Helger
 */
@Command (name = "generate",
          mixinStandardHelpOptions = true,
          description = { "Create the mutated documents of the inputs and write them to a directory, together with the report '" +
                          CXmlPermReport.DEFAULT_FILENAME_JSON +
                          "' and/or '" +
                          CXmlPermReport.DEFAULT_FILENAME_XML +
                          "'.",
                          "The documents are named <input>-<declaration>-<variant>.xml, in combine mode <input>-c<index>.xml." })
public final class GenerateCommand extends AbstractInputCommand
{
  private static final String FORMAT_JSON = "json";
  private static final String FORMAT_XML = "xml";
  private static final String FORMAT_BOTH = "both";

  /** The output directory. */
  @Option (names = { "-o", "--output-dir" },
           required = true,
           paramLabel = "DIR",
           description = "The directory to write the documents to. It is created if needed; existing files are overwritten.")
  File m_aOutputDir;

  /** <code>true</code> to not write the report. */
  @Option (names = "--no-report", description = "Do not write the report.")
  boolean m_bNoReport;

  /** The report format. */
  @Option (names = "--report-format",
           paramLabel = "FORMAT",
           description = "The format of the report: " +
                         FORMAT_JSON +
                         " (default), " +
                         FORMAT_XML +
                         " or " +
                         FORMAT_BOTH +
                         ".")
  String m_sReportFormat = FORMAT_JSON;

  /** Constructor. Called by picocli. */
  public GenerateCommand ()
  {}

  @Override
  protected void checkArguments ()
  {
    if (!FORMAT_JSON.equals (m_sReportFormat) && !FORMAT_XML.equals (m_sReportFormat) && !FORMAT_BOTH.equals (m_sReportFormat))
      throw new ParameterException (m_aSpec.commandLine (),
                                    "The report format '" + m_sReportFormat + "' is not supported - use json, xml or both");

    // All documents go into one directory, so the inputs must have different base names
    final ICommonsMap <String, File> aBaseNames = new CommonsHashMap <> ();
    for (final File aFile : m_aFiles)
    {
      final File aOther = aBaseNames.put (getBaseName (aFile), aFile);
      if (aOther != null)
        throw new ParameterException (m_aSpec.commandLine (),
                                      "The inputs '" +
                                                              aOther.getPath () +
                                                              "' and '" +
                                                              aFile.getPath () +
                                                              "' have the same base name - their documents would overwrite each other");
    }
  }

  @Override
  protected boolean isListDeclarations ()
  {
    return false;
  }

  @Override
  @NonNull
  protected Path prepareOutputDir (@NonNull final ILogHandler aLog) throws IOException
  {
    return Files.createDirectories (m_aOutputDir.toPath ());
  }

  @Override
  protected void onFinished (@NonNull final ILogHandler aLog, @NonNull final XmlPermReport aReport) throws IOException
  {
    if (m_bNoReport)
      return;
    if (!FORMAT_XML.equals (m_sReportFormat))
    {
      final Path aFile = m_aOutputDir.toPath ().resolve (CXmlPermReport.DEFAULT_FILENAME_JSON);
      Files.writeString (aFile, XmlPermReportJsonWriter.getAsString (aReport, null), StandardCharsets.UTF_8);
      aLog.info ("Wrote the report '" + aFile + "'");
    }
    if (!FORMAT_JSON.equals (m_sReportFormat))
    {
      final Path aFile = m_aOutputDir.toPath ().resolve (CXmlPermReport.DEFAULT_FILENAME_XML);
      Files.writeString (aFile, XmlPermReportXmlWriter.getAsString (aReport, null), StandardCharsets.UTF_8);
      aLog.info ("Wrote the report '" + aFile + "'");
    }
  }
}
