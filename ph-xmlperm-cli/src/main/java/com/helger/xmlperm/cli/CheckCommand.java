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
import java.nio.file.Path;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.base.log.ILogHandler;
import com.helger.xmlperm.report.XmlPermReport;

import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

/**
 * The command <code>check</code>: analyse the inputs and list their declarations, without writing
 * documents. With <code>--xsd</code> and/or <code>--sch</code> the documents are created in memory
 * and validated. With <code>--report-dir</code> the report of the run is written.
 *
 * @author Philip Helger
 */
@Command (name = "check",
          mixinStandardHelpOptions = true,
          description = { "Check the mutation declarations of the inputs, without writing the documents. With -v every declaration is listed with its variant count.",
                          "With --xsd and/or --sch the documents are created in memory and validated against the XML Schema and the Schematron.",
                          "With --report-dir the report of the run is written there." })
public final class CheckCommand extends AbstractInputCommand
{
  /** The directory of the report, <code>null</code> for no report. */
  @Option (names = "--report-dir",
           paramLabel = "DIR",
           description = "Write the report of the run to this directory (created if needed). The file names in it are those the documents would have.")
  File m_aReportDir;

  /** The report format. */
  @Option (names = "--report-format", paramLabel = "FORMAT", description = CliHelper.REPORT_FORMAT_DESCRIPTION)
  String m_sReportFormat = CliHelper.REPORT_FORMAT_JSON;

  /** Constructor. Called by picocli. */
  public CheckCommand ()
  {}

  @Override
  protected void checkArguments ()
  {
    CliHelper.checkReportFormat (m_aSpec, m_sReportFormat);
  }

  @Override
  protected boolean isListDeclarations ()
  {
    return true;
  }

  @Override
  @Nullable
  protected Path prepareOutputDir (@NonNull final ILogHandler aLog)
  {
    return null;
  }

  @Override
  protected void onFinished (@NonNull final ILogHandler aLog, @NonNull final XmlPermReport aReport) throws IOException
  {
    if (m_aReportDir != null)
      CliHelper.writeReport (aLog, aReport, Files.createDirectories (m_aReportDir.toPath ()), m_sReportFormat);
  }
}
